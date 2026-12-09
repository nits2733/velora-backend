package com.velora.backend.controller.admin;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.booking.AdminActivityResponse;
import com.velora.backend.dto.booking.AdminSummaryResponse;
import com.velora.backend.dto.booking.DailyRequestStats;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.service.booking.AdminOverviewService;
import java.math.BigDecimal;
import com.velora.backend.dto.user.AdminCustomerResponse;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.service.booking.BookingStatsService;
import com.velora.backend.service.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AdminStatsController.class, AdminCustomerController.class, AdminActivityController.class})
@WebLayerTest
class AdminControllersWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminOverviewService adminOverviewService;

    @Test
    void summaryGoesToAnAdminAndKeepsMissingDataAsNull() throws Exception {
        when(adminOverviewService.summary()).thenReturn(new AdminSummaryResponse(95L, 7, 30, new BigDecimal("4.30"), 12));

        mockMvc.perform(get("/api/admin/stats/summary").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avgTimeToAssignMinutes").value(95))
                .andExpect(jsonPath("$.avgRating").value(4.3))
                .andExpect(jsonPath("$.ratingCount").value(12));

        when(adminOverviewService.summary()).thenReturn(new AdminSummaryResponse(null, 0, 30, null, 0));
        mockMvc.perform(get("/api/admin/stats/summary").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avgRating").doesNotExist())
                .andExpect(jsonPath("$.assignedSampleSize").value(0));
    }

    @Test
    void activityReturnsTheLimitedFeedToAnAdmin() throws Exception {
        when(adminOverviewService.recentActivity(5)).thenReturn(List.of(new AdminActivityResponse(
                9L, 3L, TimelineEventType.ASSIGNED, BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING,
                "Assigned to Asha", Instant.parse("2026-12-09T10:00:00Z"))));

        mockMvc.perform(get("/api/admin/activity").param("limit", "5").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookingId").value(3))
                .andExpect(jsonPath("$[0].eventType").value("ASSIGNED"))
                .andExpect(jsonPath("$[0].toStatus").value("PENDING"));
    }

    @Test
    void activityAndSummaryAreClosedToEveryoneButAdmins() throws Exception {
        for (String path : List.of("/api/admin/activity", "/api/admin/stats/summary")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }

        verifyNoInteractions(adminOverviewService);
    }

    @MockBean
    private BookingStatsService bookingStatsService;

    @MockBean
    private UserService userService;

    @Test
    void statsReturnOneRowPerDayToAnAdmin() throws Exception {
        when(bookingStatsService.requestsByDay(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-02"), "Asia/Kolkata"))
                .thenReturn(List.of(
                        new DailyRequestStats(LocalDate.parse("2026-12-01"), 3, 1, 0),
                        new DailyRequestStats(LocalDate.parse("2026-12-02"), 0, 0, 2)));

        mockMvc.perform(get("/api/admin/stats/requests-by-day")
                        .param("from", "2026-12-01").param("to", "2026-12-02").param("zone", "Asia/Kolkata")
                        .with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].date").value("2026-12-01"))
                .andExpect(jsonPath("$[0].created").value(3))
                .andExpect(jsonPath("$[1].cancelled").value(2));
    }

    @Test
    void statsNeedBothDates() throws Exception {
        mockMvc.perform(get("/api/admin/stats/requests-by-day").param("from", "2026-12-01").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(bookingStatsService);
    }

    @Test
    void customerDetailsGoToAnAdmin() throws Exception {
        when(userService.getCustomerForAdmin(8L)).thenReturn(new AdminCustomerResponse(
                8L, "Palak Goyal", "palak@example.com", "+911234567890", Instant.parse("2026-10-01T00:00:00Z"), 4));

        mockMvc.perform(get("/api/admin/customers/8").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("palak@example.com"))
                .andExpect(jsonPath("$.phone").value("+911234567890"))
                .andExpect(jsonPath("$.bookingCount").value(4));
        verify(userService).getCustomerForAdmin(8L);
    }

    @Test
    void anUnknownCustomerIsNotFound() throws Exception {
        when(userService.getCustomerForAdmin(99L)).thenThrow(new ResourceNotFoundException("Customer not found: 99"));

        mockMvc.perform(get("/api/admin/customers/99").with(as(1L, Role.ADMIN)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bothAdminAreasAreClosedToEveryoneElse() throws Exception {
        for (String path : List.of("/api/admin/customers/8", "/api/admin/stats/requests-by-day?from=2026-12-01&to=2026-12-02")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }

        verifyNoInteractions(userService, bookingStatsService);
    }
}
