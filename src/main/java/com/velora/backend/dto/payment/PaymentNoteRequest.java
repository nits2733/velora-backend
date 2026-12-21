package com.velora.backend.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PaymentNoteRequest(@NotBlank @Size(max = 1000) String note) {
}
