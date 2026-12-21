package com.velora.backend.dto.payment;

import java.math.BigDecimal;
import java.util.List;

/** Everything about a project's money. Totals only count VERIFIED payments as paid. */
public record ProjectPaymentsResponse(Long projectId, String projectCode, BigDecimal quotationTotal, BigDecimal requestedTotal, BigDecimal paidTotal,
                                      BigDecimal pendingVerificationTotal, BigDecimal outstandingTotal, BigDecimal rejectedTotal,
                                      boolean advanceSatisfied, List<PaymentRequestResponse> requests) {
}
