package com.velora.backend.dto.commercial;

import jakarta.validation.constraints.Size;

/** What the quotation PDF prints about the company. All optional; blank clears. */
public record UpdateQuotationDocumentRequest(
        @Size(max = 200) String companyName,
        @Size(max = 500) String companyAddress,
        @Size(max = 40) String companyPhone,
        @Size(max = 200) String companyEmail,
        @Size(max = 60) String companyTaxId,
        @Size(max = 8000) String termsAndConditions,
        @Size(max = 500) String taxStatement
) {
}
