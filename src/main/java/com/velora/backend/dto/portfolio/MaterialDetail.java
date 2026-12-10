package com.velora.backend.dto.portfolio;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** One entry of the "tap to inspect" material & finish card. Only {@code name} is required. */
public record MaterialDetail(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 60) String finish,
        @Size(max = 300) String description,
        @Size(max = 150) String suitability,
        @Size(max = 150) String alternative
) {
}
