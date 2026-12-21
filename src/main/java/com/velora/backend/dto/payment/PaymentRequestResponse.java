package com.velora.backend.dto.payment;

import com.velora.backend.entity.payment.PaymentCategory;
import com.velora.backend.entity.payment.PaymentRequestStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PaymentRequestResponse(
        Long id, Long projectId, String projectCode, String customerName, Long quotationId, PaymentCategory category, String description,
        BigDecimal amount, boolean allowsPartial, String termsReference, LocalDate dueDate, PaymentRequestStatus status,
        String settlement, BigDecimal verifiedAmount, BigDecimal pendingAmount, BigDecimal outstandingAmount, BigDecimal recordableAmount,
        String createdByName, Instant createdAt, Instant sentAt, String cancelReason, List<PaymentResponse> payments
) {
}
