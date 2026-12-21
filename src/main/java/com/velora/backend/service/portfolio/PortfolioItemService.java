package com.velora.backend.service.portfolio;

import com.velora.backend.aspect.Audited;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.dto.portfolio.DesignHotspot;
import com.velora.backend.dto.portfolio.MaterialDetail;
import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.PortfolioListItemResponse;
import com.velora.backend.dto.portfolio.PortfolioSearchFilter;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse.CategoryCount;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse.StyleCount;
import com.velora.backend.dto.portfolio.SavePortfolioItemRequest;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.InteriorDesignDetails;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemHotspot;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioItemMaterialDetail;

import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.portfolio.PortfolioItemSpecifications;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.media.CloudinaryAssetResolver;
import com.velora.backend.service.media.CloudinaryCleanupService;
import com.velora.backend.util.PageResponse;
import com.velora.backend.util.Text;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PortfolioItemService {

    private final com.velora.backend.service.media.ImageUrlPolicy imageUrlPolicy;

    /** A booking is "open" until it is completed or cancelled. */
    private static final Set<BookingStatus> OPEN_BOOKING_STATUSES =
            Set.of(BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING, BookingStatus.CONFIRMED);

    /** Offered in the style picker even before any item uses them, so a new catalogue is not an empty dropdown. */
    static final List<String> SUGGESTED_STYLES = List.of(
            "Modern Minimal", "Japandi", "Warm Minimal", "Modern Classic", "Contemporary",
            "Scandinavian", "Industrial", "Traditional");

    private final PortfolioItemRepository portfolioItemRepository;
    private final PortfolioItemMapper portfolioItemMapper;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final BookingRepository bookingRepository;
    private final CloudinaryAssetResolver assetResolver;
    private final CloudinaryCleanupService cleanupService;

    /**
     * The admin's card grid. {@code sortBy} is createdAt (default), updatedAt, title, priceEstimate, or
     * mostReferenced - items ordered by how many bookings point at them, which has to be computed, so that
     * one sort loads every matching item and pages in memory (the catalogue is small enough for that).
     */
    @Transactional(readOnly = true)
    public PageResponse<PortfolioListItemResponse> search(PortfolioSearchFilter filter, String sortBy,
                                                          boolean ascending, int page, int size) {
        Specification<PortfolioItem> spec = Specification
                .where(PortfolioItemSpecifications.hasCategory(filter.categoryId()))
                .and(PortfolioItemSpecifications.matchesSearch(filter.search()))
                .and(PortfolioItemSpecifications.hasAnyStyle(filter.styles()))
                .and(PortfolioItemSpecifications.hasProfessional(filter.professionalId()))
                .and(PortfolioItemSpecifications.hasStatus(filter.status()));

        if ("mostReferenced".equals(sortBy)) {
            List<PortfolioItem> all = portfolioItemRepository.findAll(spec,
                    Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
            Map<Long, long[]> refs = referenceCounts(all.stream().map(PortfolioItem::getId).toList());
            Comparator<PortfolioItem> byRefs = Comparator.comparingLong(item -> refs.getOrDefault(item.getId(), ZERO)[0]);
            // The list is already newest first, and the sort is stable, so equal counts stay newest first.
            List<PortfolioItem> sorted = all.stream().sorted(ascending ? byRefs : byRefs.reversed()).toList();
            int from = Math.min(page * size, sorted.size());
            int to = Math.min(from + size, sorted.size());
            int totalPages = (int) Math.ceil(sorted.size() / (double) size);
            List<PortfolioListItemResponse> content = sorted.subList(from, to).stream()
                    .map(item -> listRow(item, refs)).toList();
            return new PageResponse<>(content, page, size, sorted.size(), totalPages, page + 1 >= totalPages);
        }

        Sort.Direction direction = ascending ? Sort.Direction.ASC : Sort.Direction.DESC;
        // id breaks ties so paging never repeats or skips rows that share a value.
        Sort sort = Sort.by(direction, sortField(sortBy)).and(Sort.by(direction, "id"));
        Page<PortfolioItem> items = portfolioItemRepository.findAll(spec, PageRequest.of(page, size, sort));
        Map<Long, long[]> refs = referenceCounts(items.getContent().stream().map(PortfolioItem::getId).toList());
        return PageResponse.from(items.map(item -> listRow(item, refs)));
    }

    @Transactional(readOnly = true)
    public PortfolioItemResponse getById(Long id) {
        PortfolioItem item = findItem(id);
        return toDetail(item);
    }

    /** Headline numbers and filter-tab counts over every item. */
    @Transactional(readOnly = true)
    public PortfolioStatsResponse stats() {
        List<PortfolioItem> items = portfolioItemRepository.findAllByOrderByIdDesc();

        Map<PortfolioStatus, Long> byStatus = new EnumMap<>(PortfolioStatus.class);
        for (PortfolioStatus status : PortfolioStatus.values()) {
            byStatus.put(status, 0L);
        }
        Map<Long, CategoryCount> categories = new LinkedHashMap<>();
        List<BigDecimal> prices = new ArrayList<>();
        Map<String, long[]> styleCounts = new HashMap<>();
        Map<String, String> styleSpelling = new HashMap<>();

        for (PortfolioItem item : items) {
            byStatus.merge(item.getStatus(), 1L, Long::sum);
            categories.merge(item.getCategory().getId(),
                    new CategoryCount(item.getCategory().getId(), item.getCategory().getName(), 1),
                    (a, b) -> new CategoryCount(a.categoryId(), a.name(), a.count() + 1));
            InteriorDesignDetails details = item.getInteriorDesignDetails();
            if (details != null && details.getPriceEstimate() != null) {
                prices.add(details.getPriceEstimate());
            }
            for (PortfolioItemStyleTag tag : item.getStyleTags()) {
                String key = tag.getTag().toLowerCase(Locale.ROOT);
                styleCounts.computeIfAbsent(key, k -> new long[1])[0]++;
                styleSpelling.putIfAbsent(key, tag.getTag());
            }
        }

        BigDecimal avgPrice = prices.isEmpty() ? null : prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(prices.size()), 2, RoundingMode.HALF_UP);
        StyleCount topStyle = styleCounts.entrySet().stream()
                .map(entry -> new StyleCount(styleSpelling.get(entry.getKey()), entry.getValue()[0]))
                .min(Comparator.comparingLong(StyleCount::count).reversed()
                        .thenComparing(style -> style.name().toLowerCase(Locale.ROOT)))
                .orElse(null);
        List<CategoryCount> byCategory = categories.values().stream()
                .sorted(Comparator.comparingLong(CategoryCount::count).reversed().thenComparing(CategoryCount::name))
                .toList();

        return new PortfolioStatsResponse(
                items.size(),
                categories.size(),
                bookingRepository.countByPortfolioItemIsNotNullAndStatusIn(OPEN_BOOKING_STATUSES),
                bookingRepository.referencedPortfolioItemIds().size(),
                avgPrice,
                topStyle,
                byCategory,
                byStatus);
    }

    /**
     * Every style label in use with how many items carry it (most used first), followed by the suggested
     * labels nobody uses yet with a count of 0 - the options for the style filter and the tag picker.
     */
    @Transactional(readOnly = true)
    public List<StyleCount> styles() {
        Map<String, long[]> counts = new HashMap<>();
        Map<String, String> spelling = new HashMap<>();
        for (PortfolioItem item : portfolioItemRepository.findAllByOrderByIdDesc()) {
            for (PortfolioItemStyleTag tag : item.getStyleTags()) {
                String key = tag.getTag().toLowerCase(Locale.ROOT);
                counts.computeIfAbsent(key, k -> new long[1])[0]++;
                spelling.putIfAbsent(key, tag.getTag());
            }
        }
        List<StyleCount> result = new ArrayList<>(counts.entrySet().stream()
                .map(entry -> new StyleCount(spelling.get(entry.getKey()), entry.getValue()[0]))
                .sorted(Comparator.comparingLong(StyleCount::count).reversed()
                        .thenComparing(style -> style.name().toLowerCase(Locale.ROOT)))
                .toList());
        for (String suggestion : SUGGESTED_STYLES) {
            if (!counts.containsKey(suggestion.toLowerCase(Locale.ROOT))) {
                result.add(new StyleCount(suggestion, 0));
            }
        }
        return result;
    }

    /**
     * An admin adding an item. The professional is optional - there may not be one to credit - and when given must
     * be a real professional.
     */
    @CacheEvict(value = {"portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.PORTFOLIO_SAVED, targetType = "PORTFOLIO_ITEM", summary = "Created a portfolio item")
    public PortfolioItemResponse createAsAdmin(Long professionalId, SavePortfolioItemRequest request) {
        User owner = professionalId == null ? null : loadProfessional(professionalId);
        PortfolioItem item = PortfolioItem.builder().professional(owner).build();
        applyContent(item, request, true, true);
        return portfolioItemMapper.toResponse(portfolioItemRepository.save(item), 0, 0);
    }

    /**
     * Full replacement, so the professional comes from the request too ({@code professionalId}): leaving it off
     * detaches the item from whoever it was credited to, and naming one credits that professional instead.
     */
    @CacheEvict(value = {"portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.PORTFOLIO_SAVED, targetType = "PORTFOLIO_ITEM", targetIdArg = 0, summary = "Updated portfolio item #{0}")
    public PortfolioItemResponse updateAsAdmin(Long itemId, Long professionalId, SavePortfolioItemRequest request) {
        PortfolioItem item = findItem(itemId);
        item.setProfessional(professionalId == null ? null : loadProfessional(professionalId));
        return applyUpdate(item, request, true);
    }

    /** A professional who has not been approved (or was rejected/suspended) cannot author catalogue items. */
    private static void requireApprovedProfessional(User professional) {
        ProfessionalProfile profile = professional == null ? null : professional.getProfessionalProfile();
        if (profile != null && profile.getApprovalStatus() != ProfessionalApprovalStatus.APPROVED) {
            throw new UnauthorizedActionException("Your professional account is not approved");
        }
    }

    private User loadProfessional(Long professionalId) {
        User owner = userRepository.findById(professionalId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found: " + professionalId));
        if (owner.getRole() != Role.PROFESSIONAL) {
            throw new IllegalArgumentException("Selected user is not a professional");
        }
        return owner;
    }

    @CacheEvict(value = {"portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.PORTFOLIO_DELETED, targetType = "PORTFOLIO_ITEM", targetIdArg = 0, summary = "Deleted portfolio item #{0}")
    public void deleteAsAdmin(Long itemId) {
        removeItem(findItem(itemId));
    }

    @CacheEvict(value = {"portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    public PortfolioItemResponse create(Long professionalId, SavePortfolioItemRequest request) {
        User professional = userRepository.findById(professionalId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + professionalId));

        requireApprovedProfessional(professional);
        PortfolioItem item = PortfolioItem.builder().professional(professional).build();
        applyContent(item, request, true, false);

        return portfolioItemMapper.toResponse(portfolioItemRepository.save(item), 0, 0);
    }

    /**
     * Full replacement, not a patch - every field is overwritten with what was sent, including dropping the
     * interior-design details when none of their fields is supplied this time. {@code status} alone is kept
     * when omitted.
     */
    @CacheEvict(value = {"portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    public PortfolioItemResponse update(Long professionalId, Long itemId, SavePortfolioItemRequest request) {
        PortfolioItem own = loadOwnItem(professionalId, itemId);
        requireApprovedProfessional(own.getProfessional());
        return applyUpdate(own, request, false);
    }

    private PortfolioItemResponse applyUpdate(PortfolioItem item, SavePortfolioItemRequest request, boolean byAdmin) {
        applyContent(item, request, false, byAdmin);
        return toDetail(portfolioItemRepository.save(item));
    }

    /**
     * Hard delete. Blocked while any booking still references the item - a booking points at the work sample
     * the customer was interested in, and that reference is part of the booking's own history, so the item
     * outlives the professional's wish to remove it.
     */
    @CacheEvict(value = {"portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    public void delete(Long professionalId, Long itemId) {
        PortfolioItem own = loadOwnItem(professionalId, itemId);
        requireApprovedProfessional(own.getProfessional());
        removeItem(own);
    }

    private void removeItem(PortfolioItem item) {
        if (bookingRepository.existsByPortfolioItemId(item.getId())) {
            throw new InvalidStateTransitionException(
                    "This portfolio item is referenced by an existing booking and cannot be deleted");
        }

        Set<String> released = publicIdsOf(item);
        portfolioItemRepository.delete(item);
        // Queued in this transaction; the scheduler destroys them after commit, unless another record shares one.
        cleanupService.enqueue(released);
    }

    /**
     * Publish (ACTIVE) or unpublish (DRAFT) without resending the rest of the item. A DRAFT disappears from the
     * customer app and from professional matching; ACTIVE shows it again.
     */
    @CacheEvict(value = {"portfolioSearch", "exploreDesigns", "exploreStyles"}, allEntries = true)
    @Transactional
    @Audited(action = AuditAction.PORTFOLIO_STATUS, targetType = "PORTFOLIO_ITEM", targetIdArg = 0, summary = "Set portfolio item #{0} to {1}")
    public PortfolioItemResponse updateStatus(Long itemId, PortfolioStatus status) {
        PortfolioItem item = findItem(itemId);
        item.setStatus(status);
        return toDetail(portfolioItemRepository.save(item));
    }

    /** The Cloudinary assets an item holds: its cover plus every gallery image. */
    private static Set<String> publicIdsOf(PortfolioItem item) {
        Set<String> ids = new java.util.LinkedHashSet<>();
        if (item.getCoverImagePublicId() != null) {
            ids.add(item.getCoverImagePublicId());
        }
        item.getImages().stream().map(PortfolioItemImage::getImagePublicId)
                .filter(java.util.Objects::nonNull).forEach(ids::add);
        return ids;
    }

    private PortfolioItem findItem(Long itemId) {
        return portfolioItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio item not found: " + itemId));
    }

    private PortfolioItem loadOwnItem(Long professionalId, Long itemId) {
        PortfolioItem item = findItem(itemId);

        if (item.getProfessional() == null || !item.getProfessional().getId().equals(professionalId)) {
            throw new UnauthorizedActionException("You can only modify your own portfolio items");
        }

        return item;
    }

    private Category loadCategory(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + categoryId));
    }

    // --- saving ------------------------------------------------------------------------------------

    private void applyContent(PortfolioItem item, SavePortfolioItemRequest request, boolean creating, boolean byAdmin) {
        if (request.budgetMin() != null && request.budgetMax() != null
                && request.budgetMin().compareTo(request.budgetMax()) > 0) {
            throw new IllegalArgumentException("budgetMin cannot be greater than budgetMax");
        }

        item.setTitle(request.title());
        item.setDescription(request.description());
        item.setCategory(loadCategory(request.categoryId()));
        if (byAdmin) {
            if (request.status() != null) {
                item.setStatus(request.status());
            } else if (creating) {
                item.setStatus(PortfolioStatus.ACTIVE);
            }
            item.setDisplayOrder(request.displayOrder());
            item.setBadge(Text.trimToNull(request.badge()));
        } else if (creating) {
            // What the public Explore shows is curated by Velora: a professional's item starts as a DRAFT and only an
            // admin publishes it (PATCH /portfolio/{id}/status). Status, display order and badge in the request are
            // ignored for a professional; on update the existing values are kept.
            item.setStatus(PortfolioStatus.DRAFT);
        }
        item.setCoverAspectRatio(request.coverAspectRatio());

        List<ImageRef> images = imagesFrom(request);
        if (!byAdmin) {
            images.forEach(image -> imageUrlPolicy.requireOwnImage(image.url(), "images"));
        }
        String previousCover = item.getCoverImageUrl();
        Set<String> released = publicIdsOf(item);
        item.getImages().clear();
        for (int i = 0; i < images.size(); i++) {
            item.getImages().add(PortfolioItemImage.builder().portfolioItem(item)
                    .imageUrl(images.get(i).url()).imagePublicId(images.get(i).publicId()).sortOrder(i).build());
        }
        item.setCoverImageUrl(images.isEmpty() ? null : images.get(0).url());
        item.setCoverImagePublicId(images.isEmpty() ? null : images.get(0).publicId());
        // Whatever the item held before and no longer holds is queued for destruction (after this commits).
        applyHotspots(item, request.hotspots(), !java.util.Objects.equals(previousCover, item.getCoverImageUrl()));
        applyMaterialDetails(item, request.materialDetails());
        cleanupService.markAttached(publicIdsOf(item));
        released.removeAll(publicIdsOf(item));
        cleanupService.enqueue(released);


        List<String> tags = tagsFrom(request);
        item.getStyleTags().clear();
        for (int i = 0; i < tags.size(); i++) {
            item.getStyleTags().add(PortfolioItemStyleTag.builder().portfolioItem(item).tag(tags.get(i)).sortOrder(i).build());
        }

        applyInteriorDesignDetails(item, request, tags);
    }

    /**
     * Pins belong to the cover photo. Sent (even empty): replaces them. Omitted: kept - unless the cover changed,
     * in which case they are dropped, so a pin never ends up on a different picture.
     */
    private static void applyHotspots(PortfolioItem item, List<DesignHotspot> hotspots, boolean coverChanged) {
        if (hotspots == null) {
            if (coverChanged) {
                item.getHotspots().clear();
            }
            return;
        }
        if (!hotspots.isEmpty() && item.getCoverImageUrl() == null) {
            throw new IllegalArgumentException("hotspots need a cover image: add at least one image");
        }
        item.getHotspots().clear();
        for (int i = 0; i < hotspots.size(); i++) {
            DesignHotspot spot = hotspots.get(i);
            item.getHotspots().add(PortfolioItemHotspot.builder().portfolioItem(item).x(spot.x()).y(spot.y())
                    .title(spot.title().trim()).body(Text.trimToNull(spot.body())).sortOrder(i).build());
        }
    }

    /** Sent (even empty): replaces the material details. Omitted: kept. */
    private static void applyMaterialDetails(PortfolioItem item, List<MaterialDetail> details) {
        if (details == null) {
            return;
        }
        item.getMaterialDetails().clear();
        for (int i = 0; i < details.size(); i++) {
            MaterialDetail d = details.get(i);
            item.getMaterialDetails().add(PortfolioItemMaterialDetail.builder().portfolioItem(item)
                    .name(d.name().trim()).finish(Text.trimToNull(d.finish())).description(Text.trimToNull(d.description()))
                    .suitability(Text.trimToNull(d.suitability())).alternative(Text.trimToNull(d.alternative()))
                    .sortOrder(i).build());
        }
    }

    /** The list wins; a client that only knows the single cover field gets a one-image gallery. */
    private List<ImageRef> imagesFrom(SavePortfolioItemRequest request) {
        if (request.images() == null) {
            String cover = Text.trimToNull(request.coverImageUrl());
            return cover == null ? List.of() : List.of(new ImageRef(cover, assetResolver.resolve(cover, null)));
        }
        List<String> ids = request.imagePublicIds();
        if (ids != null && ids.size() != request.images().size()) {
            throw new IllegalArgumentException("imagePublicIds must have one entry per image (use null for none)");
        }
        List<ImageRef> result = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < request.images().size(); i++) {
            String url = Text.trimToNull(request.images().get(i));
            if (url != null && seen.add(url.toLowerCase(Locale.ROOT))) {
                result.add(new ImageRef(url, assetResolver.resolve(url, ids == null ? null : ids.get(i))));
            }
        }
        return result;
    }

    /** An image URL with the Cloudinary public id behind it, when that is known. */
    private record ImageRef(String url, String publicId) {
    }

    private static List<String> tagsFrom(SavePortfolioItemRequest request) {
        if (request.styleTags() != null) {
            return cleaned(request.styleTags());
        }
        String tag = Text.trimToNull(request.styleTag());
        return tag == null ? List.of() : List.of(tag);
    }

    /** Trimmed, blanks dropped, duplicates (ignoring case) dropped, order kept. */
    private static List<String> cleaned(List<String> values) {
        List<String> result = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        for (String value : values) {
            String trimmed = Text.trimToNull(value);
            if (trimmed != null && seen.add(trimmed.toLowerCase(Locale.ROOT))) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private void applyInteriorDesignDetails(PortfolioItem item, SavePortfolioItemRequest request, List<String> tags) {
        String duration = Text.trimToNull(request.projectDuration());
        String roomSize = Text.trimToNull(request.roomSize());
        String materials = Text.trimToNull(request.materials());
        String primaryStyle = tags.isEmpty() ? null : tags.get(0);

        boolean needed = primaryStyle != null || request.priceEstimate() != null || request.areaSqft() != null
                || duration != null || roomSize != null || request.budgetMin() != null
                || request.budgetMax() != null || materials != null;
        if (!needed) {
            item.setInteriorDesignDetails(null);
            return;
        }

        InteriorDesignDetails details = item.getInteriorDesignDetails();
        if (details == null) {
            details = InteriorDesignDetails.builder().portfolioItem(item).build();
            item.setInteriorDesignDetails(details);
        }
        details.setStyleTag(primaryStyle);
        details.setPriceEstimate(request.priceEstimate());
        details.setAreaSqft(request.areaSqft());
        details.setProjectDuration(duration);
        details.setRoomSize(roomSize);
        details.setBudgetMin(request.budgetMin());
        details.setBudgetMax(request.budgetMax());
        details.setMaterials(materials);
    }

    // --- reading -----------------------------------------------------------------------------------

    private PortfolioItemResponse toDetail(PortfolioItem item) {
        long[] counts = referenceCounts(List.of(item.getId())).getOrDefault(item.getId(), ZERO);
        return portfolioItemMapper.toResponse(item, counts[0], counts[1]);
    }

    private PortfolioListItemResponse listRow(PortfolioItem item, Map<Long, long[]> refs) {
        long[] counts = refs.getOrDefault(item.getId(), ZERO);
        return portfolioItemMapper.toListResponse(item, counts[0], counts[1]);
    }

    private static final long[] ZERO = {0, 0};

    /** itemId to [all referencing bookings, open ones], for the items that have any, in one query. */
    private Map<Long, long[]> referenceCounts(Collection<Long> itemIds) {
        Map<Long, long[]> counts = new HashMap<>();
        if (itemIds.isEmpty()) {
            return counts;
        }
        bookingRepository.referenceCountsForPortfolioItems(itemIds, OPEN_BOOKING_STATUSES).forEach(row ->
                counts.put(row.getPortfolioItemId(), new long[] {row.getTotal(), row.getOpen() == null ? 0 : row.getOpen()}));
        return counts;
    }

    private static String sortField(String sortBy) {
        if (sortBy == null) {
            return "createdAt";
        }
        return switch (sortBy) {
            case "priceEstimate" -> "interiorDesignDetails.priceEstimate";
            case "title" -> "title";
            case "updatedAt" -> "updatedAt";
            default -> "createdAt";
        };
    }
}
