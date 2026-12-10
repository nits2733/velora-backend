package com.velora.backend.dto.settings;

/** The two alerts an admin can switch off. Both default to on. */
public record NotificationPreferencesResponse(boolean criticalSlaAlerts, boolean newProfessionalOnboarding) {
}
