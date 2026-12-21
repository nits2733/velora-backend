package com.velora.backend.dto.commercial;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * {@code unconfigured} lists, in words, every business value that has not been supplied yet, so the screens can say
 * what is blocking a quotation from being sent without approval. A null value always means "not configured".
 */
public record CommercialSettingsResponse(
        BigDecimal maxDiscountPercent,
        BigDecimal minMarginPercent,
        Boolean selfApprovalAllowed,
        String standardPaymentTerms,
        String companyName,
        String companyAddress,
        String companyPhone,
        String companyEmail,
        String companyTaxId,
        String termsAndConditions,
        String taxStatement,
        List<String> unconfigured,
        Instant updatedAt
) {
}
