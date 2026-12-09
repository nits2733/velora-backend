package com.velora.backend.dto.user;

import com.velora.backend.entity.user.AccountStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A reason is required to SUSPEND; it is ignored when reinstating (ACTIVE). */
public record CustomerStatusRequest(
        @NotNull AccountStatus status,
        @Size(max = 300) String reason
) {
}
