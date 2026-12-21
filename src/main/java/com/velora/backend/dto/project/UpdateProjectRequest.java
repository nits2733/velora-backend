package com.velora.backend.dto.project;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** The whole set is replaced as sent; null clears a date. */
public record UpdateProjectRequest(
        @Size(max = 5000) String description,
        LocalDate plannedStartDate,
        LocalDate plannedEndDate
) {
}
