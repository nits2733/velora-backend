package com.velora.backend.dto.payment;

import com.velora.backend.entity.payment.ThresholdBoundary;
import java.math.BigDecimal;

public record VerificationSettingsResponse(BigDecimal threshold, ThresholdBoundary boundary, boolean configured) {
}
