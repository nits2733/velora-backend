package com.velora.backend.dto.sitevisit;

import com.velora.backend.entity.sitevisit.SiteVisitStatus;

import java.time.Instant;

public record SiteVisitListItemResponse(
        Long id,
        Long bookingId,
        String customerName,
        String categoryName,
        String location,
        Long visitorId,
        String visitorName,
        Instant scheduledAt,
        SiteVisitStatus status
) {
}
