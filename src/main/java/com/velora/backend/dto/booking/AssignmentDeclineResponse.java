package com.velora.backend.dto.booking;

import java.time.Instant;

public record AssignmentDeclineResponse(
        Long id,
        Long bookingId,
        Long professionalId,
        String professionalName,
        String reason,
        Long recordedById,
        String recordedByName,
        Instant createdAt
) {
}
