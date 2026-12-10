package com.velora.backend.dto.report;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * One headline number for the window and for the equally long window before it. {@code value}/{@code previous} are

 * null (not 0, and present in the JSON even though the API omits other nulls) when there is no data; {@code change} (this − previous) and {@code changePercent} are left out when
 * either side is missing (changePercent also when previous is 0).
 */
public record ReportKpi(
        @JsonInclude(JsonInclude.Include.ALWAYS) BigDecimal value,
        @JsonInclude(JsonInclude.Include.ALWAYS) BigDecimal previous,

        @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal change,
        @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal changePercent,
        @JsonInclude(JsonInclude.Include.NON_NULL) Long sampleSize
) {

    public static ReportKpi of(BigDecimal value, BigDecimal previous, Long sampleSize) {
        BigDecimal change = value == null || previous == null ? null : value.subtract(previous).setScale(1, RoundingMode.HALF_UP);
        BigDecimal percent = value == null || previous == null || previous.signum() == 0 ? null
                : value.subtract(previous).multiply(BigDecimal.valueOf(100)).divide(previous, 1, RoundingMode.HALF_UP);
        return new ReportKpi(value, previous, change, percent, sampleSize);
    }
}
