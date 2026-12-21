package com.velora.backend.dto.sitevisit;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record ScheduleSiteVisitRequest(
        @NotNull Long bookingId,
        @NotNull Long visitorId,
        @NotNull Instant scheduledAt
) {
}
