package com.velora.backend.repository.portfolio;

import java.util.List;

/**
 * Aggregations over style tags that a derived method or a {@code Specification} cannot express (they need
 * {@code GROUP BY}). Implemented with the type-safe Criteria API in {@link PortfolioStyleStatsImpl}: no
 * {@code @Query}, no native SQL, and it runs on both PostgreSQL and the H2 used in tests.
 */
public interface PortfolioStyleStats {

    /** A style label (one spelling of it) and how many visible designs carry it. */
    record StyleTagCount(String tag, long count) {
    }

    /**
     * Style labels (case-insensitively merged) on designs a customer can see - ACTIVE, in a category that is
     * switched on and not under a hidden parent - most used first, ties by name.
     */
    List<StyleTagCount> countVisibleStyleTags();
}
