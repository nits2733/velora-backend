package com.velora.backend.dto.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectReasonRequest(@NotBlank @Size(max = 500) String reason) {
}
