package com.velora.backend.dto.settings;

/** Only the fields sent change; an omitted field keeps its current value. */
public record UpdateNotificationPreferencesRequest(Boolean criticalSlaAlerts, Boolean newProfessionalOnboarding) {
}
