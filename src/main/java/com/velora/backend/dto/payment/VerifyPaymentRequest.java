package com.velora.backend.dto.payment;

import jakarta.validation.constraints.Size;

public record VerifyPaymentRequest(@Size(max = 1000) String note) {
}
