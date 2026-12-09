package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.PortfolioStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Headline numbers for the portfolio screen, over every item (drafts included).
 *
 * <ul>
 *   <li>{@code activeBookingRefs}: open bookings (not completed or cancelled) that reference a portfolio item.</li>
 *   <li>{@code protectedItemCount}: items that cannot be deleted because some booking, in any state, references
 *       them.</li>
 *   <li>{@code avgPriceEstimate}: over the items that have one; absent when none does.</li>
 *   <li>{@code topStyle}: the style tag on the most items (ties go to the alphabetically first); absent when no
 *       item has a style.</li>
 *   <li>{@code byCategory}: item count per category, most first - the filter tabs. {@code byStatus} has both
 *       statuses, zeros included.</li>
 * </ul>
 */
public record PortfolioStatsResponse(
        long totalItems,
        long categoryCount,
        long activeBookingRefs,
        long protectedItemCount,
        BigDecimal avgPriceEstimate,
        StyleCount topStyle,
        List<CategoryCount> byCategory,
        Map<PortfolioStatus, Long> byStatus
) {

    /** A style label and how many items carry it. */
    public record StyleCount(String name, long count) {
    }

    public record CategoryCount(Long categoryId, String name, long count) {
    }
}
