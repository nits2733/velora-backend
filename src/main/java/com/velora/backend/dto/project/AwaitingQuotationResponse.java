package com.velora.backend.dto.project;

import java.math.BigDecimal;
import java.time.Instant;

/** An accepted quotation that has no project yet. */
public record AwaitingQuotationResponse(
        Long quotationId, String quotationNumber, int revision, Long bookingId, String customerName,
        String categoryName, String location, BigDecimal totalAmount, Instant acceptedOrUpdatedAt
) {
}
