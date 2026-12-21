package com.velora.backend.dto.commercial;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

/** The whole set is replaced as sent; null clears a value back to "not configured". */
public record UpdateCommercialLimitsRequest(
        @DecimalMin("0") @DecimalMax("100") BigDecimal maxDiscountPercent,
        @DecimalMin("0") @DecimalMax("100") BigDecimal minMarginPercent,
        Boolean selfApprovalAllowed
) {
}
