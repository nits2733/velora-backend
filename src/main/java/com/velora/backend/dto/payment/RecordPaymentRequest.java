package com.velora.backend.dto.payment;

import com.velora.backend.entity.payment.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record RecordPaymentRequest(@NotNull BigDecimal amount, @NotNull LocalDate paymentDate, @NotNull PaymentMethod method,
                                   @Size(max = 100) String reference, @Size(max = 1000) String notes) {
}
