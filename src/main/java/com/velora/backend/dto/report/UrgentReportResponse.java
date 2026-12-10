package com.velora.backend.dto.report;

import java.math.BigDecimal;

/** Requests created in the window, split by the urgent flag, with how fast each group got a first assignment. */
public record UrgentReportResponse(long total, long urgentCount, BigDecimal urgentPercent, Group urgent, Group normal) {

    public record Group(long count, long assignedCount, BigDecimal medianTimeToAssignMinutes) {
    }
}
