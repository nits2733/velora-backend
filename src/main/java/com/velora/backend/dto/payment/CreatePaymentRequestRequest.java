package com.velora.backend.dto.payment;

import com.velora.backend.entity.payment.PaymentCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** {@code termsReference} may be left empty only when the accepted quotation recorded payment terms; they are then copied. */
public record CreatePaymentRequestRequest(@NotNull PaymentCategory category, @NotBlank @Size(max = 500) String description, @NotNull BigDecimal amount,
                                          Boolean allowsPartial, @Size(max = 1000) String termsReference, LocalDate dueDate) {
}
