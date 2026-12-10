package com.velora.backend.dto.settings;

import com.velora.backend.entity.audit.AuditAction;

import java.time.Instant;

public record AuditLogResponse(
        Long id,
        Long actorId,
        String actorName,
        AuditAction action,
        String actionLabel,
        String summary,
        String targetType,
        Long targetId,
        Instant createdAt
) {
    public record ActionOption(String code, String label) {
    }
}
