package com.velora.backend.controller.notification;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.notification.NotificationFilter;
import com.velora.backend.dto.notification.NotificationSummaryResponse;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.notification.DeviceTokenService;
import com.velora.backend.service.notification.NotificationService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@WebLayerTest
class NotificationFeedWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private NotificationService notificationService;
    @MockBean private DeviceTokenService deviceTokenService;

    @Test
    void listPassesTypesUnreadAndUrgentThrough() throws Exception {
        when(notificationService.list(eq(1L), any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/notifications").param("type", "BOOKING_NEW_REQUEST,ASSIGNMENT_DECLINED")
                        .param("unreadOnly", "true").param("urgent", "true").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());

        ArgumentCaptor<NotificationFilter> f = ArgumentCaptor.forClass(NotificationFilter.class);
        verify(notificationService).list(eq(1L), f.capture(), any());
        assertThat(f.getValue().types()).containsExactly(NotificationType.BOOKING_NEW_REQUEST, NotificationType.ASSIGNMENT_DECLINED);
        assertThat(f.getValue().unreadOnly()).isTrue();
        assertThat(f.getValue().urgent()).isTrue();
    }

    @Test
    void anUnknownTypeIsA400() throws Exception {
        mockMvc.perform(get("/api/notifications").param("type", "NOPE").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void summaryIsAdminOnly() throws Exception {
        when(notificationService.summary(1L, "Asia/Kolkata")).thenReturn(new NotificationSummaryResponse(4, 1, 0, 30, 1, 2));

        mockMvc.perform(get("/api/notifications/summary").param("zone", "Asia/Kolkata").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unread").value(4))
                .andExpect(jsonPath("$.pendingReassignments").value(1))
                .andExpect(jsonPath("$.cancellationsToday").value(2));
        mockMvc.perform(get("/api/notifications/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications/summary").with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/notifications/summary").with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
    }
}
