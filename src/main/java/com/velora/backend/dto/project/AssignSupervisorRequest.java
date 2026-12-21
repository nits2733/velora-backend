package com.velora.backend.dto.project;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AssignSupervisorRequest(@NotNull Long userId, @Size(max = 300) String reason) {
}
