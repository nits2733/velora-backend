package com.velora.backend.controller;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.controller.quotation.QuotationController;
import com.velora.backend.controller.review.ReviewController;
import com.velora.backend.dto.quotation.QuotationResponse;
import com.velora.backend.dto.review.ReviewResponse;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.quotation.QuotationService;
import com.velora.backend.service.review.ReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({QuotationController.class, ReviewController.class})
@WebLayerTest
class AdminReadAccessWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private QuotationService quotationService;

    @MockBean
    private ReviewService reviewService;

    @Test
    void anAdminReadsTheQuotationThroughTheAdminPath() throws Exception {
        when(quotationService.getAsAdmin(10L)).thenReturn(new QuotationResponse(
                70L, 10L, QuotationStatus.SENT, null, new BigDecimal("2000"), List.of(),
                Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:00:00Z"), null, null, null, 1, null));

        mockMvc.perform(get("/api/bookings/10/quotation").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SENT"));

        verify(quotationService, never()).get(1L, 10L);
    }

    @Test
    void aCustomerStillReadsItThroughTheParticipantPath() throws Exception {
        when(quotationService.get(7L, 10L)).thenReturn(new QuotationResponse(
                70L, 10L, QuotationStatus.SENT, null, new BigDecimal("2000"), List.of(),
                Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:00:00Z"), null, null, null, 1, null));

        mockMvc.perform(get("/api/bookings/10/quotation").with(as(7L, Role.CUSTOMER)))
                .andExpect(status().isOk());

        verify(quotationService, never()).getAsAdmin(10L);
    }

    @Test
    void anAdminReadsTheReviewOfABooking() throws Exception {
        when(reviewService.getForBooking(10L)).thenReturn(new ReviewResponse(
                5L, 10L, 4, "Neat work", Instant.parse("2026-12-01T10:00:00Z")));

        mockMvc.perform(get("/api/bookings/10/review").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.comment").value("Neat work"));
    }

    @Test
    void theReviewReadIsAdminOnly() throws Exception {
        mockMvc.perform(get("/api/bookings/10/review")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/bookings/10/review").with(as(7L, Role.CUSTOMER))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/bookings/10/review").with(as(2L, Role.PROFESSIONAL))).andExpect(status().isForbidden());

        verifyNoInteractions(reviewService);
    }
}
