package com.velora.backend.dto.project;

import java.time.LocalDate;

/** All a customer sees of a project for now: its reference, planned dates and the supervisor. Nothing internal. */
public record CustomerProjectResponse(String projectCode, LocalDate plannedStartDate, LocalDate plannedEndDate, String supervisorName) {
}
