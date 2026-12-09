package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.PortfolioStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A row of the admin portfolio list: everything the card grid needs, so no second call per card. The first six
 * fields are the old summary's, unchanged, so existing readers keep working.
 */
public record PortfolioListItemResponse(
        Long id,
        String title,
        String categoryName,
        String coverImageUrl,
        BigDecimal priceEstimate,
        String styleTag,
        Long categoryId,
        PortfolioStatus status,
        List<String> styleTags,
        List<String> images,
        Long professionalId,
        String professionalName,
        long bookingRefCount,
        long activeBookingRefCount,
        Instant createdAt,
        Instant updatedAt,
        Integer displayOrder,
        String badge,
        BigDecimal coverAspectRatio
) {
}
