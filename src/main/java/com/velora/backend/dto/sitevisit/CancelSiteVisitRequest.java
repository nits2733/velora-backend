package com.velora.backend.dto.sitevisit;

import jakarta.validation.constraints.Size;

public record CancelSiteVisitRequest(@Size(max = 300) String reason) {
}
