package com.velora.backend.dto.payment;

import com.velora.backend.entity.payment.PaymentCategory;
import com.velora.backend.entity.payment.PaymentMethod;
import com.velora.backend.entity.payment.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** INTERNAL view of a payment, with its request context (so a verification queue row is self-explanatory). */
public record PaymentResponse(
        Long id, Long paymentRequestId, Long projectId, String projectCode, String customerName,
        PaymentCategory category, String requestDescription, BigDecimal requestAmount,
        BigDecimal amount, LocalDate paymentDate, PaymentMethod method, String reference, String notes,
        PaymentStatus status, boolean verificationRequired, boolean autoAccepted,
        String recordedByName, Instant recordedAt, String decidedByName, Instant decidedAt, String decisionNote,
        List<Proof> proofs
) {
    public record Proof(Long id, String fileName, String contentType, int sizeBytes, String uploadedByName, Instant uploadedAt) {
    }
}
