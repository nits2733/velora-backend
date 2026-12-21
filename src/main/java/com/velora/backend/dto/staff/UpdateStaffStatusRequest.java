package com.velora.backend.dto.staff;

import com.velora.backend.entity.user.AccountStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateStaffStatusRequest(@NotNull AccountStatus status) {
}
