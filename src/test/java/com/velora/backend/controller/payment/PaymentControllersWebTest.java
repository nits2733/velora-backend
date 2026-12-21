package com.velora.backend.controller.payment;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.payment.CustomerPaymentsResponse;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.service.payment.PaymentRequestService;
import com.velora.backend.service.payment.PaymentService;
import com.velora.backend.service.payment.PaymentVerificationSettingsService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static com.velora.backend.controller.common.WebLayerSupport.asStaff;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PaymentController.class, CustomerPaymentController.class})
@WebLayerTest
class PaymentControllersWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private PaymentRequestService requests;
    @MockBean private PaymentService payments;
    @MockBean private PaymentVerificationSettingsService settings;

    @Test
    void customersProfessionalsAndAnonymousNeverReachTheInternalPaymentApi() throws Exception {
        for (String path : List.of("/api/projects/1/payments", "/api/projects/1/payments/history", "/api/payments/verification-queue", "/api/payments/verification-settings", "/api/payments/5",
                "/api/payments/5/proofs/9/content")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }
        for (String path : List.of("/api/payments/5/verify", "/api/payments/5/reject", "/api/payments/5/withdraw", "/api/payments/5/reverse", "/api/payment-requests/1/send",
                "/api/payment-requests/1/cancel", "/api/projects/1/payment-requests")) {
            mockMvc.perform(post(path).with(as(2L, Role.CUSTOMER)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"note\":\"x\",\"category\":\"FINAL\",\"description\":\"d\",\"amount\":1}")).andExpect(status().isForbidden());
        }
        mockMvc.perform(put("/api/payments/verification-settings").with(as(2L, Role.CUSTOMER)).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/payment-requests/1/payments").file(new MockMultipartFile("files", "a.png", "image/png", new byte[]{1}))
                .file(new MockMultipartFile("data", "", "application/json", "{\"amount\":1,\"paymentDate\":\"2026-01-01\",\"method\":\"CASH\"}".getBytes()))
                .with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
        verifyNoInteractions(requests, payments, settings);
    }

    @Test
    void rejectionAndWithdrawalWithoutAReasonAreRefusedAtTheBoundary() throws Exception {
        for (String action : List.of("reject", "withdraw", "reverse")) {
            mockMvc.perform(post("/api/payments/5/" + action).with(asStaff(4L, Permission.VERIFY_PAYMENTS)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(post("/api/payments/5/" + action).with(asStaff(4L, Permission.VERIFY_PAYMENTS)).contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"  \"}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/projects/1/payment-requests").with(asStaff(4L, Permission.RECORD_PAYMENTS)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(payments, requests);
    }

    @Test
    void aCustomerGetsOnlyTheirOwnPaymentsAndAnotherCustomersIsA404() throws Exception {
        when(requests.customerView(2L, 10L)).thenReturn(new CustomerPaymentsResponse(new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.00"), List.of()));
        mockMvc.perform(get("/api/bookings/10/project/payments").with(as(2L, Role.CUSTOMER)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outstandingTotal").value(100.0))
                .andExpect(jsonPath("$.requests").isArray()).andExpect(jsonPath("$.recordedBy").doesNotExist());
        when(requests.customerView(3L, 10L)).thenThrow(new ResourceNotFoundException("Project not found"));
        mockMvc.perform(get("/api/bookings/10/project/payments").with(as(3L, Role.CUSTOMER))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bookings/10/project/payments")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/bookings/10/project/payments").with(asStaff(4L, Permission.RECORD_PAYMENTS))).andExpect(status().isForbidden());
    }
}
