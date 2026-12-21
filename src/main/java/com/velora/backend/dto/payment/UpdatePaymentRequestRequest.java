package com.velora.backend.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdatePaymentRequestRequest(@NotBlank @Size(max = 500) String description, @NotNull BigDecimal amount, Boolean allowsPartial,
                                          @NotBlank @Size(max = 1000) String termsReference, LocalDate dueDate) {
}
