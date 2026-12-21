package com.velora.backend.controller.payment;

import com.velora.backend.dto.payment.CustomerPaymentsResponse;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.payment.PaymentRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bookings/{bookingId}/project/payments")
@RequiredArgsConstructor
@Tag(name = "Payments (customer)", description = "A customer's own payment requests and received payments. Nothing internal is exposed")
public class CustomerPaymentController {

    private final PaymentRequestService service;

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Payment requests sent to me, what is received, awaiting confirmation and outstanding")
    public ResponseEntity<CustomerPaymentsResponse> mine(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long bookingId) {
        return ResponseEntity.ok(service.customerView(principal.getId(), bookingId));
    }
}
