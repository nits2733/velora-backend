package com.velora.backend.dto.payment;

import com.velora.backend.entity.payment.ThresholdBoundary;
import java.math.BigDecimal;

/** Both values, or neither (neither = unconfigured: every payment needs a Director). */
public record UpdateVerificationSettingsRequest(BigDecimal threshold, ThresholdBoundary boundary) {
}
