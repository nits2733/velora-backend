package com.velora.backend.dto.booking;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReassignProfessionalRequest(
        @NotNull Long professionalId,
        @Size(max = 500) String reason
) {
}
