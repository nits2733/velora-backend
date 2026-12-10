package com.velora.backend.controller.admin;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.report.ProfessionalLeaderboardResponse;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.report.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminReportController.class)
@WebLayerTest
class AdminReportControllerWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private ReportService reportService;

    @Test
    void everyReportIsAdminOnly() throws Exception {
        for (String path : List.of("overview", "breakdowns", "professionals", "trend", "demand-heatmap", "quotation-funnel", "urgent")) {
            mockMvc.perform(get("/api/admin/reports/" + path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/admin/reports/" + path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin/reports/" + path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(reportService);
    }

    @Test
    void overviewPassesTheWindowAndFiltersThrough() throws Exception {
        mockMvc.perform(get("/api/admin/reports/overview").param("from", "2026-11-10").param("to", "2026-12-09")
                        .param("zone", "Asia/Kolkata").param("categoryId", "3").param("city", "Pune")
                        .param("requestType", "INDIVIDUAL_SERVICE").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());

        verify(reportService).overview(LocalDate.parse("2026-11-10"), LocalDate.parse("2026-12-09"), "Asia/Kolkata", 3L,
                "Pune", RequestType.INDIVIDUAL_SERVICE);
    }

    @Test
    void anUnknownRequestTypeOrABadDateIsA400() throws Exception {
        mockMvc.perform(get("/api/admin/reports/overview").param("requestType", "NOPE").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/reports/overview").param("from", "10-11-2026").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theLeaderboardCapsThePageSizeAndDefaultsTheSort() throws Exception {
        when(reportService.professionals(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new ProfessionalLeaderboardResponse(List.of(), 0, 100, 0, 0, true, 148));

        mockMvc.perform(get("/api/admin/reports/professionals").param("size", "999").param("direction", "asc")
                        .with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveProfessionals").value(148));

        verify(reportService).professionals(eq(null), eq(null), eq(null), eq(null), eq(null), eq("rating"), eq(true), eq(0), eq(100));
    }
}
