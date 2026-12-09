package com.velora.backend.dto.booking;

/**
 * How a professional's match score was made up. Each part is the points actually earned; the
 * maximums are 30, 20, 15, 15, 15 and 5, which add up to the 100-point total.
 */
public record ScoreBreakdown(
        int specialization,
        int portfolio,
        int experience,
        int location,
        int rating,
        int budgetFit
) {
}
