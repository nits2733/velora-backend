package com.velora.backend.dto.payment;

import com.velora.backend.entity.payment.PaymentCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * What a customer may see. No staff names, notes, references, proofs or verification detail: an unconfirmed payment is
 * shown as awaiting confirmation and is not counted as paid; one that could not be accepted shows no reason.
 */
public record CustomerPaymentsResponse(BigDecimal requestedTotal, BigDecimal paidTotal, BigDecimal awaitingConfirmationTotal, BigDecimal outstandingTotal,
                                       List<Request> requests) {
    public record Request(Long id, PaymentCategory category, String description, BigDecimal amount, LocalDate dueDate, String status,
                          BigDecimal paidAmount, BigDecimal awaitingConfirmationAmount, BigDecimal outstandingAmount, List<Payment> payments) {
    }

    /** {@code state}: RECEIVED (confirmed, has a receipt number), AWAITING_CONFIRMATION or NOT_ACCEPTED. */
    public record Payment(Long id, BigDecimal amount, LocalDate paymentDate, String method, String state, String receiptNumber, Instant recordedAt) {
    }
}
