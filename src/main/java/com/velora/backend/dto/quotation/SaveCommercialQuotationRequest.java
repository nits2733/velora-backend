package com.velora.backend.dto.quotation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * The Admin's draft: internal cost lines plus margin and discount decide the price; {@code lineItems} are what
 * the customer reads and must add up to the price before discount (checked when the quotation is submitted or sent,
 * so a half-finished draft can still be saved).
 */
public record SaveCommercialQuotationRequest(
        @Size(max = 2000) String notes,
        @Future Instant validUntil,
        @Size(max = 1000) String paymentTerms,
        @Size(max = 1000) String specialTerms,
        @DecimalMin("0") @DecimalMax("99.99") BigDecimal marginPercent,
        @DecimalMin("0") @DecimalMax("100") BigDecimal discountPercent,
        @NotNull @Size(max = 100) List<@Valid CostLineRequest> costLines,
        @NotNull @Size(max = 50) List<@Valid QuotationLineItemRequest> lineItems
) {
}
