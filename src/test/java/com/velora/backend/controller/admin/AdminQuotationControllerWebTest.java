package com.velora.backend.controller.admin;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.quotation.AdminQuotationFilter;
import com.velora.backend.dto.quotation.AdminQuotationResponse;
import com.velora.backend.dto.quotation.AdminQuotationStatsResponse;
import com.velora.backend.dto.quotation.QuotationDisplayStatus;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.RateLimitExceededException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.service.quotation.AdminQuotationService;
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
import java.util.EnumMap;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminQuotationController.class)
@WebLayerTest
class AdminQuotationControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminQuotationService adminQuotationService;

    private static AdminQuotationResponse row(long id, QuotationDisplayStatus display) {
        return new AdminQuotationResponse(id, 2034L, QuotationStatus.SENT, display, new BigDecimal("18450"),
                Instant.parse("2026-12-10T00:00:00Z"), Instant.parse("2026-12-16T09:00:00Z"), null, null,
                Instant.parse("2026-12-31T00:00:00Z"), null, 4L, true, 1L, "Rohan Deshmukh", 10L, "Vikram Mehta",
                "Painting", "Pune", null, null, null, null, null);
    }

    @Test
    void theListPassesEveryFilterAndTheSortThrough() throws Exception {
        when(adminQuotationService.list(any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(row(884, QuotationDisplayStatus.SENT)), 0, 20, 1, 1, true));

        mockMvc.perform(get("/api/admin/quotations")
                        .param("status", "EXPIRED").param("unanswered", "true").param("unansweredDays", "5")
                        .param("search", "QT-884").param("professionalId", "10").param("customerId", "1")
                        .param("bookingId", "2034").param("from", "2026-12-01").param("to", "2026-12-31")
                        .param("zone", "Asia/Kolkata").param("sortBy", "unansweredFirst").param("direction", "asc")
                        .param("page", "1").param("size", "10")
                        .with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].displayStatus").value("SENT"))
                .andExpect(jsonPath("$.content[0].daysSinceSent").value(4))
                .andExpect(jsonPath("$.content[0].unanswered").value(true))
                .andExpect(jsonPath("$.content[0].customerName").value("Rohan Deshmukh"));

        ArgumentCaptor<AdminQuotationFilter> filter = ArgumentCaptor.forClass(AdminQuotationFilter.class);
        verify(adminQuotationService).list(filter.capture(), eq(1), eq(10));
        AdminQuotationFilter f = filter.getValue();
        assertThat(f.status()).isEqualTo(QuotationDisplayStatus.EXPIRED);
        assertThat(f.unanswered()).isTrue();
        assertThat(f.unansweredDays()).isEqualTo(5);
        assertThat(f.search()).isEqualTo("QT-884");
        assertThat(f.professionalId()).isEqualTo(10L);
        assertThat(f.customerId()).isEqualTo(1L);
        assertThat(f.bookingId()).isEqualTo(2034L);
        assertThat(f.from()).isEqualTo(LocalDate.parse("2026-12-01"));
        assertThat(f.to()).isEqualTo(LocalDate.parse("2026-12-31"));
        assertThat(f.zone()).isEqualTo("Asia/Kolkata");
        assertThat(f.sortBy()).isEqualTo("unansweredFirst");
        assertThat(f.ascending()).isTrue();
    }

    @Test
    void theListDefaultsAndCapsThePageSizeAndRejectsAnUnknownStatus() throws Exception {
        when(adminQuotationService.list(any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 50, 0, 0, true));

        mockMvc.perform(get("/api/admin/quotations").param("size", "999").param("page", "-1").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());
        ArgumentCaptor<AdminQuotationFilter> filter = ArgumentCaptor.forClass(AdminQuotationFilter.class);
        verify(adminQuotationService).list(filter.capture(), eq(0), eq(50));
        assertThat(filter.getValue().sortBy()).isEqualTo("createdAt");
        assertThat(filter.getValue().ascending()).isFalse();
        assertThat(filter.getValue().unanswered()).isFalse();

        mockMvc.perform(get("/api/admin/quotations").param("status", "NOPE").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statsPassTheWindowAndReturnTheTabCounts() throws Exception {
        EnumMap<QuotationDisplayStatus, Long> byStatus = new EnumMap<>(QuotationDisplayStatus.class);
        for (QuotationDisplayStatus s : QuotationDisplayStatus.values()) {
            byStatus.put(s, 1L);
        }
        when(adminQuotationService.stats("Asia/Kolkata", LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"), null))
                .thenReturn(new AdminQuotationStatsResponse(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"),
                        new BigDecimal("125250"), 6, new BigDecimal("20875"), new BigDecimal("68.4"),
                        new BigDecimal("65.3"), 2, 3, byStatus));

        mockMvc.perform(get("/api/admin/quotations/stats").param("zone", "Asia/Kolkata")
                        .param("from", "2026-12-01").param("to", "2026-12-31").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuotedValue").value(125250))
                .andExpect(jsonPath("$.acceptanceRate").value(68.4))
                .andExpect(jsonPath("$.acceptanceRatePrev").value(65.3))
                .andExpect(jsonPath("$.unansweredCount").value(2))
                .andExpect(jsonPath("$.byStatus.EXPIRED").value(1));
    }

    @Test
    void theDetailAndAnUnknownId() throws Exception {
        when(adminQuotationService.get(884L)).thenReturn(row(884, QuotationDisplayStatus.SENT));
        when(adminQuotationService.get(99L)).thenThrow(new ResourceNotFoundException("Quotation not found: 99"));

        mockMvc.perform(get("/api/admin/quotations/884").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(884))
                .andExpect(jsonPath("$.bookingId").value(2034));
        mockMvc.perform(get("/api/admin/quotations/99").with(as(1L, Role.ADMIN)))
                .andExpect(status().isNotFound());
    }

    @Test
    void theReminderEndpointMapsItsErrors() throws Exception {
        when(adminQuotationService.sendReminder(884L)).thenReturn(row(884, QuotationDisplayStatus.SENT));
        when(adminQuotationService.sendReminder(881L)).thenThrow(new InvalidStateTransitionException("not waiting"));
        when(adminQuotationService.sendReminder(879L)).thenThrow(new RateLimitExceededException("already reminded"));

        mockMvc.perform(post("/api/admin/quotations/884/reminder").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/quotations/881/reminder").with(as(1L, Role.ADMIN)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/admin/quotations/879/reminder").with(as(1L, Role.ADMIN)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void everythingIsClosedToNonAdmins() throws Exception {
        for (String path : List.of("/api/admin/quotations", "/api/admin/quotations/stats", "/api/admin/quotations/884")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/api/admin/quotations/884/reminder").with(as(2L, Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/quotations/884/reminder")).andExpect(status().isUnauthorized());

        verifyNoInteractions(adminQuotationService);
    }
}
