package com.velora.backend.controller.admin;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.settings.NotificationPreferencesResponse;
import com.velora.backend.dto.settings.SystemStatusResponse;
import com.velora.backend.dto.settings.UpdateNotificationPreferencesRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.settings.AdminSettingsService;
import com.velora.backend.service.settings.SystemStatusService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminSettingsController.class)
@WebLayerTest
class AdminSettingsControllerWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private AdminSettingsService adminSettingsService;
    @MockBean private SystemStatusService systemStatusService;
    @MockBean private AuditLogService auditLogService;
    @MockBean private com.velora.backend.security.ClientIpResolver clientIpResolver;


    @Test
    void everyEndpointIsAdminOnly() throws Exception {
        for (String path : List.of("/api/admin/settings/preferences", "/api/admin/system/status",
                "/api/admin/audit-log", "/api/admin/audit-log/actions")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }
        mockMvc.perform(put("/api/admin/settings/preferences").with(as(2L, Role.CUSTOMER))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        verifyNoInteractions(adminSettingsService, systemStatusService, auditLogService);
    }

    @Test
    void preferencesAreReadAndUpdatedForTheSignedInAdmin() throws Exception {
        when(adminSettingsService.getPreferences(1L)).thenReturn(new NotificationPreferencesResponse(true, true));
        when(adminSettingsService.updatePreferences(eq(1L), any())).thenReturn(new NotificationPreferencesResponse(false, true));

        mockMvc.perform(get("/api/admin/settings/preferences").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criticalSlaAlerts").value(true));
        mockMvc.perform(put("/api/admin/settings/preferences").with(as(1L, Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"criticalSlaAlerts\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criticalSlaAlerts").value(false));

        verify(adminSettingsService).updatePreferences(1L, new UpdateNotificationPreferencesRequest(false, null));
    }

    @Test
    void systemStatusIsReturned() throws Exception {
        when(systemStatusService.status()).thenReturn(new SystemStatusResponse(Instant.parse("2026-12-10T10:00:00Z"),
                SystemStatusResponse.Status.UP, List.of(new SystemStatusResponse.Component(
                "database", "Database", SystemStatusResponse.Status.UP, 12L, "ok", null))));

        mockMvc.perform(get("/api/admin/system/status").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overall").value("UP"))
                .andExpect(jsonPath("$.components[0].latencyMs").value(12));
    }

    @Test
    void auditLogPassesFiltersThroughAndCapsThePageSize() throws Exception {
        when(auditLogService.list(any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 50, 0, 0, true));

        mockMvc.perform(get("/api/admin/audit-log").param("action", "BOOKING_CANCELLED").param("actorId", "4")
                        .param("from", "2026-12-01").param("to", "2026-12-10").param("zone", "Asia/Kolkata")
                        .param("size", "999").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(auditLogService).list(eq(AuditAction.BOOKING_CANCELLED), eq(4L), eq(LocalDate.parse("2026-12-01")),
                eq(LocalDate.parse("2026-12-10")), eq("Asia/Kolkata"), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void anUnknownActionCodeIsA400() throws Exception {
        mockMvc.perform(get("/api/admin/audit-log").param("action", "NOPE").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());
    }
}
