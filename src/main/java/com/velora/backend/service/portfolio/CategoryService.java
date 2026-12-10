package com.velora.backend.service.portfolio;

import com.velora.backend.aspect.Audited;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.dto.portfolio.CategoryReassignResponse;
import com.velora.backend.dto.portfolio.CreateCategoryRequest;
import com.velora.backend.dto.portfolio.PatchCategoryRequest;
import com.velora.backend.dto.portfolio.ReassignCategoryRequest;
import com.velora.backend.dto.portfolio.UpdateCategoryRequest;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.PortfolioItem;

import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.service.media.CloudinaryAssetResolver;
import com.velora.backend.service.media.CloudinaryCleanupService;
import com.velora.backend.util.Text;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final BookingRepository bookingRepository;
    private final PortfolioItemRepository portfolioItemRepository;
    private final PortfolioItemMapper portfolioItemMapper;
    private final CloudinaryAssetResolver assetResolver;
    private final CloudinaryCleanupService cleanupService;

    /**
     * Top-level categories with their subcategories, in display order. Customers get only what is switched on;
     * the admin can ask for everything. A hidden parent hides its whole subtree.
     */
    @Cacheable(value = "categories", key = "#includeInactive")
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAllCategories(boolean includeInactive) {
        return categoryRepository.findByParentIsNull().stream()
                .filter(category -> includeInactive || category.isActive())
                .sorted(PortfolioItemMapper.DISPLAY_ORDER)
                .map(category -> portfolioItemMapper.toCategoryTreeResponse(category, includeInactive))
                .toList();
    }

    @CacheEvict(value = {"categories", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.CATEGORY_CREATED, targetType = "CATEGORY", summary = "Created a category")
    public CategoryResponse createCategory(CreateCategoryRequest request) {
        Category category = Category.builder()
                .name(request.name().trim())
                .description(request.description())
                .imageUrl(Text.trimToNull(request.imageUrl()))
                .imagePublicId(assetResolver.resolve(Text.trimToNull(request.imageUrl()), null))
                .active(request.active() == null || request.active())
                .build();
        applyPresentation(category, request.displayOrder(), request.icon(), request.blurb(), request.scope(),
                request.browseGroup(), request.typicalJobs());
        if (request.parentId() == null) {
            if (request.serviceGroup() == null) {
                throw new IllegalArgumentException("serviceGroup is required for a top-level category");
            }
            if (categoryRepository.existsByParentIsNullAndNameIgnoreCase(category.getName())) {
                throw new DuplicateResourceException("Category already exists: " + category.getName());
            }
            category.setServiceGroup(request.serviceGroup());
        } else {
            Category parent = requireValidParent(request.parentId());
            if (categoryRepository.existsByParentIdAndNameIgnoreCase(parent.getId(), category.getName())) {
                throw new DuplicateResourceException("Subcategory already exists: " + category.getName());
            }
            category.setParent(parent);
            category.setServiceGroup(parent.getServiceGroup());
        }
        if (category.getImagePublicId() != null) {
            cleanupService.markAttached(List.of(category.getImagePublicId()));
        }
        return portfolioItemMapper
.toCategoryResponse(categoryRepository.save(category));
    }

    // portfolioSearch pages embed the category name, so a rename/re-parent must evict them too
    @CacheEvict(value = {"categories", "portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.CATEGORY_UPDATED, targetType = "CATEGORY", targetIdArg = 0, summary = "Updated category #{0}")
    public CategoryResponse updateCategory(Long id, UpdateCategoryRequest request) {
        Category category = findOrThrow(id);
        String name = request.name().trim();

        if (request.parentId() == null) {
            if (request.serviceGroup() == null) {
                throw new IllegalArgumentException("serviceGroup is required for a top-level category");
            }
            if (categoryRepository.existsByParentIsNullAndNameIgnoreCaseAndIdNot(name, id)) {
                throw new DuplicateResourceException("Category already exists: " + name);
            }
            category.setParent(null);
            category.setServiceGroup(request.serviceGroup());
            if (category.getSubcategories() != null) {
                category.getSubcategories().forEach(child -> child.setServiceGroup(request.serviceGroup()));
            }
        } else {
            if (request.parentId().equals(id)) {
                throw new IllegalArgumentException("A category cannot be its own parent");
            }
            Category parent = requireValidParent(request.parentId());
            if (categoryRepository.existsByParentId(id)) {
                throw new IllegalArgumentException("A category that has subcategories cannot become a subcategory");
            }
            if (categoryRepository.existsByParentIdAndNameIgnoreCaseAndIdNot(parent.getId(), name, id)) {
                throw new DuplicateResourceException("Subcategory already exists: " + name);
            }
            category.setParent(parent);
            category.setServiceGroup(parent.getServiceGroup());
        }

        category.setName(name);
        category.setDescription(request.description());
        if (request.imageUrl() != null) {
            replaceImage(category, Text.trimToNull(request.imageUrl()), null);
        }
        if (request.active() != null) {
            category.setActive(request.active());
        }
        applyPresentation(category, request.displayOrder(), request.icon(), request.blurb(), request.scope(),
                request.browseGroup(), request.typicalJobs());
        return portfolioItemMapper.toCategoryResponse(categoryRepository.save(category));
    }

    @CacheEvict(value = {"categories", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.CATEGORY_DELETED, targetType = "CATEGORY", targetIdArg = 0, summary = "Deleted category #{0}")
    public void deleteCategory(Long id) {
        Category category = findOrThrow(id);
        assertDeletable(category);
        if (portfolioItemRepository.existsByCategoryId(id)) {
            throw new InvalidStateTransitionException("Category is referenced by portfolio items and cannot be deleted");
        }
        String releasedImage = category.getImagePublicId();
        categoryRepository.delete(category);
        cleanupService.enqueue(releasedImage == null ? List.of() : List.of(releasedImage));
    }

    @CacheEvict(value = {"categories", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    public CategoryResponse updateImage(Long categoryId, String imageUrl, String publicId) {
        Category category = findOrThrow(categoryId);
        replaceImage(category, Text.trimToNull(imageUrl), publicId);
        return portfolioItemMapper.toCategoryResponse(categoryRepository.save(category));
    }

    /**
     * Partial update
: omitted fields are left alone; empty strings clear optional text fields. See
     * {@link PatchCategoryRequest}. Re-parenting is not done here.
     */
    @CacheEvict(value = {"categories", "portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.CATEGORY_UPDATED, targetType = "CATEGORY", targetIdArg = 0, summary = "Updated category #{0}")
    public CategoryResponse patchCategory(Long id, PatchCategoryRequest request) {
        Category category = findOrThrow(id);
        if (request.name() != null) {
            String name = request.name().trim();
            if (name.isEmpty()) {
                throw new IllegalArgumentException("name cannot be blank");
            }
            boolean duplicate = category.getParent() == null
                    ? categoryRepository.existsByParentIsNullAndNameIgnoreCaseAndIdNot(name, id)
                    : categoryRepository.existsByParentIdAndNameIgnoreCaseAndIdNot(category.getParent().getId(), name, id);
            if (duplicate) {
                throw new DuplicateResourceException("Category already exists: " + name);
            }
            category.setName(name);
        }
        if (request.serviceGroup() != null) {
            if (category.getParent() != null) {
                if (request.serviceGroup() != category.getServiceGroup()) {
                    throw new IllegalArgumentException("A subcategory inherits its service group from its parent");
                }
            } else {
                category.setServiceGroup(request.serviceGroup());
                if (category.getSubcategories() != null) {
                    category.getSubcategories().forEach(child -> child.setServiceGroup(request.serviceGroup()));
                }
            }
        }
        if (request.description() != null) {
            category.setDescription(Text.trimToNull(request.description()));
        }
        if (request.imageUrl() != null) {
            replaceImage(category, Text.trimToNull(request.imageUrl()), request.imagePublicId());
        }
        if (request.active() != null) {
            category.setActive(request.active());
        }
        if (request.displayOrder() != null) {
            category.setDisplayOrder(request.displayOrder());
        }
        if (request.icon() != null) {
            category.setIcon(Text.trimToNull(request.icon()));
        }
        if (request.blurb() != null) {
            category.setBlurb(Text.trimToNull(request.blurb()));
        }
        if (request.scope() != null) {
            category.setScope(Text.trimToNull(request.scope()));
        }
        if (request.browseGroup() != null) {
            category.setBrowseGroup(Text.trimToNull(request.browseGroup()));
        }
        if (request.typicalJobs() != null) {
            category.getTypicalJobs().clear();
            request.typicalJobs().stream().map(Text::trimToNull).filter(java.util.Objects::nonNull).distinct()
                    .forEach(category.getTypicalJobs()::add);
        }
        return portfolioItemMapper.toCategoryResponse(categoryRepository.save(category));
    }

    /**
     * Moves every portfolio item of {@code sourceId} into the target category and, if asked, deletes the emptied
     * source - all in one transaction, so a refused deletion leaves nothing moved. The target must be a different,
     * visible category of the same service group; the deletion keeps its usual protections (no subcategories, no
     * bookings).
     */
    @CacheEvict(value = {"categories", "portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.CATEGORY_PORTFOLIO_REASSIGNED, targetType = "CATEGORY", targetIdArg = 0, summary = "Moved portfolio items out of category #{0}")
    public CategoryReassignResponse reassignPortfolio(Long sourceId, ReassignCategoryRequest request) {
        if (sourceId.equals(request.targetCategoryId())) {
            throw new IllegalArgumentException("Target category must differ from the source category");
        }
        Category source = findOrThrow(sourceId);
        Category target = findOrThrow(request.targetCategoryId());
        if (source.getServiceGroup() != target.getServiceGroup()) {
            throw new IllegalArgumentException("Cannot move designs between service groups ("
                    + source.getServiceGroup() + " to " + target.getServiceGroup() + ")");
        }
        if (!target.isActive() || (target.getParent() != null && !target.getParent().isActive())) {
            throw new InvalidStateTransitionException("Target category is hidden; reassigning would hide the designs");
        }
        if (request.shouldDeleteSource()) {
            assertDeletable(source);
        }
        List<PortfolioItem> items = portfolioItemRepository.findByCategoryId(sourceId);
        items.forEach(item -> item.setCategory(target));
        portfolioItemRepository.saveAll(items);
        if (request.shouldDeleteSource()) {
            String releasedImage = source.getImagePublicId();
            categoryRepository.delete(source);
            cleanupService.enqueue(releasedImage == null ? List.of() : List.of(releasedImage));
        }
        return new CategoryReassignResponse(sourceId, target.getId(), items.size(), request.shouldDeleteSource());
    }

    /** Sets (or, with a null url, clears) the image and queues the replaced Cloudinary asset for destruction. */
    private void replaceImage(Category category, String newUrl, String suppliedPublicId) {
        String oldId = category.getImagePublicId();
        String newId = assetResolver.resolve(newUrl, suppliedPublicId);
        category.setImageUrl(newUrl);
        category.setImagePublicId(newId);
        cleanupService.markAttached(newId == null ? List.of() : List.of(newId));
        if (oldId != null && !oldId.equals(newId)) {
            cleanupService.enqueue(List.of(oldId));
        }
    }

    private void assertDeletable(Category category) {
        if (categoryRepository.existsByParentId(category.getId())) {
            throw new InvalidStateTransitionException("Category has subcategories and cannot be deleted");
        }
        if (bookingRepository.existsByCategoryId(category.getId())) {
            throw new InvalidStateTransitionException("Category is referenced by bookings and cannot be deleted");
        }
    }

    /** Replaces how the customer app presents the category; blanks are stored as nothing. */
    private static void applyPresentation(Category category, Integer displayOrder, String icon, String blurb,
                                          String scope, String browseGroup, List<String> typicalJobs) {
        category.setDisplayOrder(displayOrder);
        category.setIcon(Text.trimToNull(icon));
        category.setBlurb(Text.trimToNull(blurb));
        category.setScope(Text.trimToNull(scope));
        category.setBrowseGroup(Text.trimToNull(browseGroup));
        category.getTypicalJobs().clear();
        if (typicalJobs != null) {
            typicalJobs.stream().map(Text::trimToNull).filter(java.util.Objects::nonNull).distinct()
                    .forEach(category.getTypicalJobs()::add);
        }
    }

    private Category findOrThrow(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
    }

    private Category requireValidParent(Long parentId) {
        Category parent = findOrThrow(parentId);
        if (parent.getParent() != null) {
            throw new IllegalArgumentException("Categories support at most two levels; parent must be top-level");
        }
        return parent;
    }
}
