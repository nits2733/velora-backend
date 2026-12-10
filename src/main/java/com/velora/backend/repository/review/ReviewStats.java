package com.velora.backend.repository.review;

import java.time.Instant;
import java.util.Map;

/** Aggregation over reviews that needs {@code GROUP BY}; Criteria API, no {@code @Query}. */
public interface ReviewStats {

    /** Star rating to number of reviews created in {@code [from, before)} (either bound may be null). Missing stars are absent. */
    Map<Integer, Long> countByRating(Instant from, Instant before);
}
