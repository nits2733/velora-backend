package com.velora.backend.dto.project;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Converts an accepted quotation into a project. Repeating the same request returns the project already created. */
public record CreateProjectRequest(
        @NotNull Long quotationId,
        @Size(max = 5000) String description,
        LocalDate plannedStartDate,
        LocalDate plannedEndDate,
        Long primarySupervisorId
) {
}
