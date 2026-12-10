package com.velora.backend.dto.portfolio;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * One design in full, for its own page. {@code images} is the whole gallery, in order, starting with the cover.
 * The project facts ({@code areaSqft}, {@code projectDuration}, {@code roomSize}, the budget range,
 * {@code materials}) are whatever the admin filled in; a design is a reference, so the app should present them
 * as indicative. Fields without a value are omitted from the JSON.
 */
public record ExploreDesignDetailResponse(
        Long id,
        String title,
        String description,
        Long categoryId,
        String categoryName,
        String coverImageUrl,
        BigDecimal coverAspectRatio,
        String badge,
        List<String> styleTags,
        List<String> images,
        BigDecimal priceEstimate,
        BigDecimal areaSqft,
        String projectDuration,
        String roomSize,
        BigDecimal budgetMin,
        BigDecimal budgetMax,
        String materials,
        Instant createdAt,
        List<DesignHotspot> hotspots,
        List<MaterialDetail> materialDetails
) {

    /** The shape before hotspots and material details. */
    public ExploreDesignDetailResponse(Long id, String title, String description, Long categoryId, String categoryName,
                                       String coverImageUrl, BigDecimal coverAspectRatio, String badge,
                                       List<String> styleTags, List<String> images, BigDecimal priceEstimate,
                                       BigDecimal areaSqft, String projectDuration, String roomSize,
                                       BigDecimal budgetMin, BigDecimal budgetMax, String materials, Instant createdAt) {
        this(id, title, description, categoryId, categoryName, coverImageUrl, coverAspectRatio, badge, styleTags,
                images, priceEstimate, areaSqft, projectDuration, roomSize, budgetMin, budgetMax, materials,
                createdAt, null, null);
    }
}

