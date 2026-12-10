package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.PortfolioStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A portfolio item in full. {@code coverImageUrl} is the first of {@code images}; {@code styleTag} the first of
 * {@code styleTags}. {@code bookingRefCount} counts every booking that points at the item (any such booking
 * blocks deleting it); {@code activeBookingRefCount} only those still open (not completed or cancelled).
 */
public record PortfolioItemResponse(
        Long id,
        String title,
        String description,
        CategoryResponse category,
        Long professionalId,
        String professionalName,
        String coverImageUrl,
        BigDecimal priceEstimate,
        String styleTag,
        Instant createdAt,
        PortfolioStatus status,
        List<String> images,
        List<String> styleTags,
        BigDecimal areaSqft,
        String projectDuration,
        String roomSize,
        BigDecimal budgetMin,
        BigDecimal budgetMax,
        String materials,
        Instant updatedAt,
        long bookingRefCount,
        long activeBookingRefCount,
        Integer displayOrder,
        String badge,
        BigDecimal coverAspectRatio,
        String coverImagePublicId,
        List<ImageAsset> imageAssets,
        List<DesignHotspot> hotspots,
        List<MaterialDetail> materialDetails
) {

    /** The shape before hotspots and material details. */
    public PortfolioItemResponse(Long id, String title, String description, CategoryResponse category,
                                 Long professionalId, String professionalName, String coverImageUrl,
                                 BigDecimal priceEstimate, String styleTag, Instant createdAt, PortfolioStatus status,
                                 List<String> images, List<String> styleTags, BigDecimal areaSqft,
                                 String projectDuration, String roomSize, BigDecimal budgetMin, BigDecimal budgetMax,
                                 String materials, Instant updatedAt, long bookingRefCount, long activeBookingRefCount,
                                 Integer displayOrder, String badge, BigDecimal coverAspectRatio,
                                 String coverImagePublicId, List<ImageAsset> imageAssets) {
        this(id, title, description, category, professionalId, professionalName, coverImageUrl, priceEstimate,
                styleTag, createdAt, status, images, styleTags, areaSqft, projectDuration, roomSize, budgetMin,
                budgetMax, materials, updatedAt, bookingRefCount, activeBookingRefCount, displayOrder, badge,
                coverAspectRatio, coverImagePublicId, imageAssets, null, null);
    }


    /** The shape before display order, badge and aspect ratio existed. */
    public PortfolioItemResponse(Long id, String title, String description, CategoryResponse category,
                                 Long professionalId, String professionalName, String coverImageUrl,
                                 BigDecimal priceEstimate, String styleTag, Instant createdAt, PortfolioStatus status,
                                 List<String> images, List<String> styleTags, BigDecimal areaSqft,
                                 String projectDuration, String roomSize, BigDecimal budgetMin, BigDecimal budgetMax,
                                 String materials, Instant updatedAt, long bookingRefCount, long activeBookingRefCount) {
        this(id, title, description, category, professionalId, professionalName, coverImageUrl, priceEstimate,
                styleTag, createdAt, status, images, styleTags, areaSqft, projectDuration, roomSize, budgetMin,
                budgetMax, materials, updatedAt, bookingRefCount, activeBookingRefCount, null, null, null, null, List.of());
    }

    /** The shape before the Cloudinary public ids existed. */
    public PortfolioItemResponse(Long id, String title, String description, CategoryResponse category,
                                 Long professionalId, String professionalName, String coverImageUrl,
                                 BigDecimal priceEstimate, String styleTag, Instant createdAt, PortfolioStatus status,
                                 List<String> images, List<String> styleTags, BigDecimal areaSqft,
                                 String projectDuration, String roomSize, BigDecimal budgetMin, BigDecimal budgetMax,
                                 String materials, Instant updatedAt, long bookingRefCount, long activeBookingRefCount,
                                 Integer displayOrder, String badge, BigDecimal coverAspectRatio) {
        this(id, title, description, category, professionalId, professionalName, coverImageUrl, priceEstimate,
                styleTag, createdAt, status, images, styleTags, areaSqft, projectDuration, roomSize, budgetMin,
                budgetMax, materials, updatedAt, bookingRefCount, activeBookingRefCount, displayOrder, badge,
                coverAspectRatio, null, List.of());
    }

    /** One gallery image with its Cloudinary public id (null for a legacy / external image), in display order. */
    public record ImageAsset(String url, String publicId, int sortOrder) {
    }
}
