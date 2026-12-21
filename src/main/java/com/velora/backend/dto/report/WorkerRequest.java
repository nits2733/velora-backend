package com.velora.backend.dto.report;

import com.velora.backend.entity.workforce.WorkerType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record WorkerRequest(@NotBlank @Size(max = 150) String fullName, @NotNull WorkerType workerType, @NotBlank @Size(max = 80) String trade) {
}
