package com.velora.backend.dto.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CustomerFlagRequest(
        @NotNull Boolean flagged,
        @Size(max = 300) String reason
) {
}
