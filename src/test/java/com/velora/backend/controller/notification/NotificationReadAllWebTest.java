package com.velora.backend.controller.notification;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.notification.DeviceTokenService;
import com.velora.backend.service.notification.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@WebLayerTest
class NotificationReadAllWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NotificationService notificationService;

    @MockBean
    private DeviceTokenService deviceTokenService;

    @Test
    void readAllMarksOnlyTheCallersOwnNotificationsAndIsNotMistakenForAnId() throws Exception {
        mockMvc.perform(patch("/api/notifications/read-all").with(as(7L, Role.CUSTOMER)))
                .andExpect(status().isNoContent());

        verify(notificationService).markAllRead(7L);
    }

    @Test
    void readAllNeedsASignedInUser() throws Exception {
        mockMvc.perform(patch("/api/notifications/read-all")).andExpect(status().isUnauthorized());

        verifyNoInteractions(notificationService);
    }
}
