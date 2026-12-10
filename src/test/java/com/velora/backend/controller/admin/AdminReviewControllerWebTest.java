package com.velora.backend.controller.admin;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.review.AdminReviewFilter;
import com.velora.backend.dto.review.AdminReviewResponse;
import com.velora.backend.dto.review.AdminReviewSummaryResponse;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.review.AdminReviewService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminReviewController.class)
@WebLayerTest
class AdminReviewControllerWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private AdminReviewService adminReviewService;

    @Test
    void listPassesFiltersThroughAndShapesTheRow() throws Exception {
        when(adminReviewService.list(any(), anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(
                new AdminReviewResponse(5L, 2, "Late", Instant.parse("2026-12-09T00:00:00Z"), 2028L, "GRV-2028",
                        10L, "Vikram", "Painting", 1L, "Rohan")), 0, 20, 1, 1, true));

        mockMvc.perform(get("/api/admin/reviews").param("maxRating", "3").param("professionalId", "10")
                        .param("from", "2026-12-01").param("to", "2026-12-31").param("zone", "Asia/Kolkata")
                        .param("search", "GRV-2028").param("sortBy", "rating").param("direction", "asc")
                        .param("size", "999").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingRef").value("GRV-2028"))
                .andExpect(jsonPath("$.content[0].professionalName").value("Vikram"))
                .andExpect(jsonPath("$.content[0].customerName").value("Rohan"));

        ArgumentCaptor<AdminReviewFilter> f = ArgumentCaptor.forClass(AdminReviewFilter.class);
        verify(adminReviewService).list(f.capture(), eq(0), eq(50));
        assertThat(f.getValue().maxRating()).isEqualTo(3);
        assertThat(f.getValue().professionalId()).isEqualTo(10L);
        assertThat(f.getValue().from()).isEqualTo(LocalDate.parse("2026-12-01"));
        assertThat(f.getValue().sortBy()).isEqualTo("rating");
        assertThat(f.getValue().ascending()).isTrue();
    }

    @Test
    void summaryReturnsTheService() throws Exception {
        when(adminReviewService.summary(any(), any(), any())).thenReturn(new AdminReviewSummaryResponse(null, null, 3,
                new BigDecimal("4.33"), List.of(new AdminReviewSummaryResponse.StarCount(5, 2)), 0,
                new AdminReviewSummaryResponse.Positive(30, 3, 3, new BigDecimal("100.0")),
                new AdminReviewSummaryResponse.MonthOverMonth(null, 0, null, 0, null)));

        mockMvc.perform(get("/api/admin/reviews/summary").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.average").value(4.33))
                .andExpect(jsonPath("$.distribution[0].rating").value(5));
    }

    @Test
    void onlyAdminsAllowed() throws Exception {
        mockMvc.perform(get("/api/admin/reviews")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/reviews").with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/reviews/summary").with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        verifyNoInteractions(adminReviewService);
    }
}
