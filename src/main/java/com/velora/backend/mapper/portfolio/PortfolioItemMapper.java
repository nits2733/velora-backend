package com.velora.backend.mapper.portfolio;

import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.dto.portfolio.DesignHotspot;
import com.velora.backend.dto.portfolio.MaterialDetail;

import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.PortfolioItemSummaryResponse;
import com.velora.backend.dto.portfolio.PortfolioListItemResponse;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.InteriorDesignDetails;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Component
public class PortfolioItemMapper {

    public CategoryResponse toCategoryResponse(Category category) {
        return categoryResponse(category, List.of());
    }

    public CategoryResponse toCategoryTreeResponse(Category category) {
        return toCategoryTreeResponse(category, true);
    }

    /**
     * A category with its subcategories, in display order. Hidden subcategories are left out unless
     * {@code includeInactive} - the admin sees everything, customers only what is switched on.
     */
    public CategoryResponse toCategoryTreeResponse(Category category, boolean includeInactive) {
        List<CategoryResponse> children = category.getSubcategories() == null ? List.of()
                : category.getSubcategories().stream()
                        .filter(child -> includeInactive || child.isActive())
                        .sorted(DISPLAY_ORDER)
                        .map(this::toCategoryResponse)
                        .toList();
        return categoryResponse(category, children);
    }

    /** Lower display order first, categories without one after, then by name. */
    public static final Comparator<Category> DISPLAY_ORDER = Comparator
            .comparing(Category::getDisplayOrder, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(category -> category.getName().toLowerCase(Locale.ROOT));

    private CategoryResponse categoryResponse(Category category, List<CategoryResponse> children) {
        return new CategoryResponse(category.getId(), category.getName(), category.getDescription(),
                category.getServiceGroup(), category.getImageUrl(),
                category.getParent() != null ? category.getParent().getId() : null, children,
                category.isActive(), category.getDisplayOrder(), category.getIcon(), category.getBlurb(),
                category.getScope(), category.getBrowseGroup(),
                category.getTypicalJobs() == null ? List.of() : List.copyOf(category.getTypicalJobs()),
                category.getImagePublicId());
    }

    /** The compact form embedded in a booking; deliberately without owner, counts or status. */
    public PortfolioItemSummaryResponse toSummaryResponse(PortfolioItem item) {
        InteriorDesignDetails details = item.getInteriorDesignDetails();
        return new PortfolioItemSummaryResponse(
                item.getId(),
                item.getTitle(),
                item.getCategory().getName(),
                item.getCoverImageUrl(),
                details != null ? details.getPriceEstimate() : null,
                details != null ? details.getStyleTag() : null
        );
    }

    /** A row of the admin list, with how many bookings reference the item. */
    public PortfolioListItemResponse toListResponse(PortfolioItem item, long bookingRefCount, long activeBookingRefCount) {
        InteriorDesignDetails details = item.getInteriorDesignDetails();
        return new PortfolioListItemResponse(
                item.getId(),
                item.getTitle(),
                item.getCategory().getName(),
                item.getCoverImageUrl(),
                details != null ? details.getPriceEstimate() : null,
                details != null ? details.getStyleTag() : null,
                item.getCategory().getId(),
                item.getStatus(),
                tagsOf(item),
                imagesOf(item),
                item.getProfessional() != null ? item.getProfessional().getId() : null,
                item.getProfessional() != null ? item.getProfessional().getFullName() : null,
                bookingRefCount,
                activeBookingRefCount,
                item.getCreatedAt(),
                item.getUpdatedAt(),
                item.getDisplayOrder(),
                item.getBadge(),
                item.getCoverAspectRatio()
        );
    }

    public PortfolioItemResponse toResponse(PortfolioItem item) {
        return toResponse(item, 0, 0);
    }

    public PortfolioItemResponse toResponse(PortfolioItem item, long bookingRefCount, long activeBookingRefCount) {
        InteriorDesignDetails details = item.getInteriorDesignDetails();
        return new PortfolioItemResponse(
                item.getId(),
                item.getTitle(),
                item.getDescription(),
                toCategoryResponse(item.getCategory()),
                item.getProfessional() != null ? item.getProfessional().getId() : null,
                item.getProfessional() != null ? item.getProfessional().getFullName() : null,
                item.getCoverImageUrl(),
                details != null ? details.getPriceEstimate() : null,
                details != null ? details.getStyleTag() : null,
                item.getCreatedAt(),
                item.getStatus(),
                imagesOf(item),
                tagsOf(item),
                details != null ? details.getAreaSqft() : null,
                details != null ? details.getProjectDuration() : null,
                details != null ? details.getRoomSize() : null,
                details != null ? details.getBudgetMin() : null,
                details != null ? details.getBudgetMax() : null,
                details != null ? details.getMaterials() : null,
                item.getUpdatedAt(),
                bookingRefCount,
                activeBookingRefCount,
                item.getDisplayOrder(),
                item.getBadge(),
                item.getCoverAspectRatio(),
                item.getCoverImagePublicId(),
                item.getImages().stream()
                        .map(image -> new PortfolioItemResponse.ImageAsset(image.getImageUrl(), image.getImagePublicId(), image.getSortOrder()))
                        .toList(),
                hotspotsOf(item),
                materialDetailsOf(item)
        );
    }

    /** The pins in order, or null when there are none (so the JSON omits the field). */
    public static List<DesignHotspot> hotspotsOf(PortfolioItem item) {
        return item.getHotspots().isEmpty() ? null : item.getHotspots().stream()
                .map(h -> new DesignHotspot(h.getX(), h.getY(), h.getTitle(), h.getBody())).toList();
    }

    /** The material inspector entries in order, or null when there are none. */
    public static List<MaterialDetail> materialDetailsOf(PortfolioItem item) {
        return item.getMaterialDetails().isEmpty() ? null : item.getMaterialDetails().stream()
                .map(m -> new MaterialDetail(m.getName(), m.getFinish(), m.getDescription(), m.getSuitability(), m.getAlternative()))
                .toList();
    }

    private static List<String> imagesOf(PortfolioItem item) {
        return item.getImages().stream().map(PortfolioItemImage::getImageUrl).toList();
    }

    private static List<String> tagsOf(PortfolioItem item) {
        return item.getStyleTags().stream().map(PortfolioItemStyleTag::getTag).toList();
    }
}
