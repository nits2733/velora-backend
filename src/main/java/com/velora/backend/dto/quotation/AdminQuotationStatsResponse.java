package com.velora.backend.dto.quotation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * Headline numbers for the quotations screen.
 *
 * <ul>
 *   <li>{@code from}/{@code to}: the created-date window the figures cover; absent means all time (and then
 *       {@code acceptanceRatePrev} is absent too, since there is no earlier period to compare).</li>
 *   <li>{@code totalQuotedValue}, {@code quotationCount}, {@code avgQuotationValue}: quotations that have
 *       actually been offered (everything except DRAFT), created in the window.</li>
 *   <li>{@code acceptanceRate}: percent, accepted / (accepted + rejected + expired) - quotations that have
 *       reached an outcome. Ones still waiting for an answer are not counted either way. Absent when none
 *       has reached an outcome. {@code acceptanceRatePrev} is the same figure for the equally long window
 *       just before.</li>
 *   <li>{@code unansweredCount}: right now (not windowed), SENT quotations not expired and sent at least
 *       {@code unansweredDays} days ago.</li>
 *   <li>{@code byStatus}: every display status, zeros included, for the window - the tab badges.</li>
 * </ul>
 */
public record AdminQuotationStatsResponse(
        LocalDate from,
        LocalDate to,
        BigDecimal totalQuotedValue,
        long quotationCount,
        BigDecimal avgQuotationValue,
        BigDecimal acceptanceRate,
        BigDecimal acceptanceRatePrev,
        long unansweredCount,
        int unansweredDays,
        Map<QuotationDisplayStatus, Long> byStatus
) {
}
