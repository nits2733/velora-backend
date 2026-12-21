package com.velora.backend.dto.project;

import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.project.SupervisorRole;

import java.time.LocalDate;

public record ProjectListItem(
        Long id,
        String projectCode,
        ProjectStatus status,
        Long bookingId,
        String customerName,
        String categoryName,
        String location,
        String primarySupervisorName,
        int supervisorCount,
        LocalDate plannedStartDate,
        LocalDate plannedEndDate,
        boolean delayed,
        boolean readyForExecution,
        SupervisorRole myRole
) {
}
