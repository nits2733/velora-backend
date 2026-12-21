package com.velora.backend.dto.commercial;

import jakarta.validation.constraints.Size;

public record UpdatePaymentTermsRequest(@Size(max = 1000) String standardPaymentTerms) {
}
