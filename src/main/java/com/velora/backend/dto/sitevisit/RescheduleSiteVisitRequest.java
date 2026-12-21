package com.velora.backend.dto.sitevisit;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/** New time, and optionally a different visitor (null keeps the current one). */
public record RescheduleSiteVisitRequest(@NotNull Instant scheduledAt, Long visitorId) {
}
