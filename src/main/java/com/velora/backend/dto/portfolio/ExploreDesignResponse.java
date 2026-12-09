package com.velora.backend.dto.portfolio;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A design as a customer sees it in a list. Deliberately plain: no professional, no status, no internal
 * counts. {@code summary} is the start of the description. {@code coverAspectRatio} is the cover's width over
 * height, so a grid can size the tile before the image loads. {@code badge} is a short label for the image.
 * Fields without a value are omitted from the JSON.
 */
public record ExploreDesignResponse(
        Long id,
        String title,
        String summary,
        Long categoryId,
        String categoryName,
        String coverImageUrl,
        BigDecimal coverAspectRatio,
        String badge,
        List<String> styleTags,
        int imageCount,
        BigDecimal priceEstimate,
        Instant createdAt
) {
}
