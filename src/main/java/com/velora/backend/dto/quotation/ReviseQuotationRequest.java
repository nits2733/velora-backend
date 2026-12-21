package com.velora.backend.dto.quotation;

import jakarta.validation.constraints.Size;

public record ReviseQuotationRequest(@Size(max = 1000) String reason) {
}
