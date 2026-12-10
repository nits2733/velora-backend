package com.velora.backend.service.settings;

import com.velora.backend.aspect.Audited;
import com.velora.backend.dto.settings.NotificationPreferencesResponse;
import com.velora.backend.dto.settings.UpdateNotificationPreferencesRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.user.AdminSettings;
import com.velora.backend.repository.user.AdminSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AdminSettingsService {

    private final AdminSettingsRepository adminSettingsRepository;

    @Transactional(readOnly = true)
    public NotificationPreferencesResponse getPreferences(Long adminId) {
        return adminSettingsRepository.findById(adminId)
                .map(AdminSettingsService::toResponse)
                .orElseGet(() -> new NotificationPreferencesResponse(true, true));
    }

    @Audited(action = AuditAction.PREFERENCES_UPDATED, targetType = "USER", targetIdArg = 0,
            summary = "Updated notification preferences")
    @Transactional
    public NotificationPreferencesResponse updatePreferences(Long adminId, UpdateNotificationPreferencesRequest request) {
        AdminSettings settings = adminSettingsRepository.findById(adminId)
                .orElseGet(() -> AdminSettings.builder().userId(adminId).build());
        if (request.criticalSlaAlerts() != null) {
            settings.setNotifySlaAlerts(request.criticalSlaAlerts());
        }
        if (request.newProfessionalOnboarding() != null) {
            settings.setNotifyProfessionalSignups(request.newProfessionalOnboarding());
        }
        settings.setUpdatedAt(Instant.now());
        return toResponse(adminSettingsRepository.save(settings));
    }

    private static NotificationPreferencesResponse toResponse(AdminSettings s) {
        return new NotificationPreferencesResponse(s.isNotifySlaAlerts(), s.isNotifyProfessionalSignups());
    }
}
