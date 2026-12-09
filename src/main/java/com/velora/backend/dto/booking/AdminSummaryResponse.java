package com.velora.backend.dto.booking;

import java.math.BigDecimal;

/**
 * Headline numbers for the admin dashboard. {@code avgTimeToAssignMinutes} covers requests assigned in the
 * last {@code windowDays} days and is null when there were none; {@code avgRating} is the platform-wide
 * average over every rated professional, weighted by how many reviews each has, and is null before the
 * first review.
 */
public record AdminSummaryResponse(
        Long avgTimeToAssignMinutes,
        long assignedSampleSize,
        int windowDays,
        BigDecimal avgRating,
        long ratingCount
) {
}
