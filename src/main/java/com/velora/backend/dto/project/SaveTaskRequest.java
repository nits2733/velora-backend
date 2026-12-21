package com.velora.backend.dto.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record SaveTaskRequest(@NotBlank @Size(max = 200) String title, @NotNull LocalDate deadline, @NotNull Long responsibleId) {
}
