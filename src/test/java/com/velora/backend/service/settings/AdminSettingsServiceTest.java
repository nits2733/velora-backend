package com.velora.backend.service.settings;

import com.velora.backend.dto.settings.NotificationPreferencesResponse;
import com.velora.backend.dto.settings.UpdateNotificationPreferencesRequest;
import com.velora.backend.entity.user.AdminSettings;
import com.velora.backend.repository.user.AdminSettingsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminSettingsServiceTest {

    @Mock private AdminSettingsRepository repository;
    @InjectMocks private AdminSettingsService service;

    @Test
    void anAdminWithNoRowGetsBothAlertsOn() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertThat(service.getPreferences(1L)).isEqualTo(new NotificationPreferencesResponse(true, true));
    }

    @Test
    void updateChangesOnlyTheFieldsSent() {
        AdminSettings existing = AdminSettings.builder().userId(1L).notifySlaAlerts(true).notifyProfessionalSignups(false).build();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(any(AdminSettings.class))).thenAnswer(i -> i.getArgument(0));

        NotificationPreferencesResponse result = service.updatePreferences(1L,
                new UpdateNotificationPreferencesRequest(false, null));

        assertThat(result).isEqualTo(new NotificationPreferencesResponse(false, false));
    }

    @Test
    void firstUpdateCreatesTheRowWithDefaultsForTheOtherToggle() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        when(repository.save(any(AdminSettings.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(service.updatePreferences(1L, new UpdateNotificationPreferencesRequest(null, false)))
                .isEqualTo(new NotificationPreferencesResponse(true, false));
    }
}
