package com.velora.backend.dto.project;

import com.velora.backend.entity.project.ProjectEventType;
import com.velora.backend.entity.project.SupervisorRole;

import java.time.Instant;
import java.util.List;

public record ProjectHistoryResponse(List<Event> events, List<Assignment> assignments) {
    public record Event(Long id, ProjectEventType type, Long actorId, String actorName, String note, Instant at) {
    }
    /** Every supervisor assignment ever made, ended ones included. */
    public record Assignment(Long userId, String name, SupervisorRole role, Instant assignedAt, String assignedByName,
                             Instant endedAt, String endedByName, String endReason) {
    }
}
