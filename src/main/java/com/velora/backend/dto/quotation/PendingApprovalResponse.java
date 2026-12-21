package com.velora.backend.dto.quotation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PendingApprovalResponse(
        Long quotationId,
        Long bookingId,
        String quotationNumber,
        String customerName,
        String categoryName,
        BigDecimal finalAmount,
        BigDecimal discountPercent,
        BigDecimal effectiveMarginPercent,
        List<String> reasons,
        String requestedByName,
        Instant requestedAt
) {
}
