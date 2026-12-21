package com.velora.backend.dto.sitevisit;

import jakarta.validation.constraints.Size;

/** What the visitor writes down: all three fields are replaced as sent (null clears). Internal only. */
public record SiteVisitRecordRequest(
        @Size(max = 5000) String customerRequirements,
        @Size(max = 10000) String inspectionReport,
        @Size(max = 5000) String technicalHandoff
) {
}
