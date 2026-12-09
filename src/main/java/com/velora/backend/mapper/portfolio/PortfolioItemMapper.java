package com.velora.backend.mapper.portfolio;

import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.PortfolioItemSummaryResponse;
import com.velora.backend.dto.portfolio.PortfolioListItemResponse;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.InteriorDesignDetails;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PortfolioItemMapper {

    public CategoryResponse toCategoryResponse(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getDescription(),
                category.getServiceGroup(), category.getImageUrl(),
                category.getParent() != null ? category.getParent().getId() : null, List.of());
    }

    public CategoryResponse toCategoryTreeResponse(Category category) {
        List<CategoryResponse> children = category.getSubcategories() == null ? List.of()
                : category.getSubcategories().stream().map(this::toCategoryResponse).toList();
        return new CategoryResponse(category.getId(), category.getName(), category.getDescription(),
                category.getServiceGroup(), category.getImageUrl(),
                category.getParent() != null ? category.getParent().getId() : null, children);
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
                item.getUpdatedAt()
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
                activeBookingRefCount
        );
    }

    private static List<String> imagesOf(PortfolioItem item) {
        return item.getImages().stream().map(PortfolioItemImage::getImageUrl).toList();
    }

    private static List<String> tagsOf(PortfolioItem item) {
        return item.getStyleTags().stream().map(PortfolioItemStyleTag::getTag).toList();
    }
}
