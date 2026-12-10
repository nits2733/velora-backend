package com.velora.backend.dto.review;

import java.time.LocalDate;

/**
 * What the admin reviews list can be narrowed by. All optional. {@code rating} is an exact star count,
 * {@code maxRating} keeps that many stars or fewer (3 = the "low-rated" tab). {@code from}/{@code to} are review
 * dates, inclusive, in {@code zone} (default UTC). {@code search} matches the comment, either person's name, or a
 * booking reference such as {@code GRV-2028} / a bare booking id. {@code sortBy}: createdAt (default) or rating.
 */
public record AdminReviewFilter(
        Integer rating,
        Integer maxRating,
        Long professionalId,
        Long customerId,
        LocalDate from,
        LocalDate to,
        String zone,
        String search,
        String sortBy,
        boolean ascending
) {
}
