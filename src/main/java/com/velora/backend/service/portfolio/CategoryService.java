package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.dto.portfolio.CreateCategoryRequest;
import com.velora.backend.dto.portfolio.UpdateCategoryRequest;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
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
    public CategoryResponse createCategory(CreateCategoryRequest request) {
        Category category = Category.builder()
                .name(request.name().trim())
                .description(request.description())
                .imageUrl(request.imageUrl())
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
        return portfolioItemMapper.toCategoryResponse(categoryRepository.save(category));
    }

    // portfolioSearch pages embed the category name, so a rename/re-parent must evict them too
    @CacheEvict(value = {"categories", "portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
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
            category.setImageUrl(request.imageUrl());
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
    public void deleteCategory(Long id) {
        Category category = findOrThrow(id);
        if (categoryRepository.existsByParentId(id)) {
            throw new InvalidStateTransitionException("Category has subcategories and cannot be deleted");
        }
        if (bookingRepository.existsByCategoryId(id)) {
            throw new InvalidStateTransitionException("Category is referenced by bookings and cannot be deleted");
        }
        if (portfolioItemRepository.existsByCategoryId(id)) {
            throw new InvalidStateTransitionException("Category is referenced by portfolio items and cannot be deleted");
        }
        categoryRepository.delete(category);
    }

    @CacheEvict(value = {"categories", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    public CategoryResponse updateImage(Long categoryId, String imageUrl) {
        Category category = findOrThrow(categoryId);
        category.setImageUrl(imageUrl);
        return portfolioItemMapper.toCategoryResponse(categoryRepository.save(category));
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
