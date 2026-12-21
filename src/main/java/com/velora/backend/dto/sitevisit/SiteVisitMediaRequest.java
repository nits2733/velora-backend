package com.velora.backend.dto.sitevisit;

import com.velora.backend.entity.sitevisit.SiteVisitMediaType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A file already uploaded through {@code POST /api/media/upload} (folder {@code site-visits}); only its URL is stored. */
public record SiteVisitMediaRequest(
        @NotNull SiteVisitMediaType type,
        @NotBlank @Size(max = 1000) String url,
        @Size(max = 300) String caption
) {
}
