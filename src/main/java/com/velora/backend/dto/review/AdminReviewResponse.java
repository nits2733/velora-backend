package com.velora.backend.dto.review;

import java.time.Instant;

/**
 * One review in the admin list. {@code bookingRef} is the booking's display reference ("GRV-" + booking id), the
 * same one the admin quotations search understands. {@code professionalSpecialization} is omitted when the
 * professional has no profile.
 */
public record AdminReviewResponse(
        Long id,
        Integer rating,
        String comment,
        Instant createdAt,
        Long bookingId,
        String bookingRef,
        Long professionalId,
        String professionalName,
        String professionalSpecialization,
        Long customerId,
        String customerName
) {
}
