package com.velora.backend.dto.sitevisit;

import com.velora.backend.entity.sitevisit.MeasurementUnit;
import com.velora.backend.entity.sitevisit.SiteVisitMediaType;
import com.velora.backend.entity.sitevisit.SiteVisitStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** The full INTERNAL view of a visit. Never returned to a customer (see {@link CustomerSiteVisitResponse}). */
public record SiteVisitResponse(
        Long id,
        Long bookingId,
        String customerName,
        String customerPhone,
        String categoryName,
        String location,
        Long visitorId,
        String visitorName,
        Instant scheduledAt,
        SiteVisitStatus status,
        String customerRequirements,
        String inspectionReport,
        String technicalHandoff,
        String cancellationReason,
        Instant completedAt,
        List<Measurement> measurements,
        List<Media> media,
        Instant createdAt
) {
    public record Measurement(Long id, String areaLabel, BigDecimal length, BigDecimal width, BigDecimal height,
                              MeasurementUnit unit, String notes) {
    }

    public record Media(Long id, SiteVisitMediaType type, String url, String caption, Instant createdAt) {
    }
}
