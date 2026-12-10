package com.velora.backend.dto.report;

import java.math.BigDecimal;

/**
 * Quotations sent in the window. {@code expired} = still SENT past its validity date; {@code awaiting} = SENT and
 * still valid. Acceptance = accepted ÷ (accepted + rejected + expired). {@code medianHoursToDecision} is over the
 * ones that were accepted or rejected.
 */
public record QuotationFunnelResponse(long sent, long viewed, long accepted, long rejected, long expired, long awaiting,
                                      BigDecimal acceptanceRate, BigDecimal medianHoursToDecision,
                                      long decisionSampleSize) {
}
