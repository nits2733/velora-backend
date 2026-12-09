package com.velora.backend.dto.professional;

import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * An admin's decision. {@code status} may be APPROVED, REJECTED or SUSPENDED (PENDING is only ever the
 * starting state); a reason is required for the last two, because the professional is told why.
 */
public record ProfessionalApprovalRequest(
        @NotNull ProfessionalApprovalStatus status,
        @Size(max = 300) String reason
) {
}
