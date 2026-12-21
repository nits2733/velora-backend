package com.velora.backend.dto.sitevisit;

import com.velora.backend.entity.sitevisit.SiteVisitStatus;

import java.time.Instant;

/**
 * Everything a customer may see about a site visit: when, who, and the status. Measurements, photos, videos,
 * requirements notes, the report and the handoff are internal and deliberately have no field here.
 */
public record CustomerSiteVisitResponse(Long id, Instant scheduledAt, String visitorName, SiteVisitStatus status) {
}
