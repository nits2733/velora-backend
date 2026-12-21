package com.velora.backend.dto.estimate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A photo already uploaded through {@code POST /api/media/upload} (folder {@code estimates}). */
public record EstimateMediaRequest(@NotBlank @Size(max = 1000) String url, @Size(max = 300) String caption) {
}
