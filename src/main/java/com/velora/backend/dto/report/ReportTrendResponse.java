package com.velora.backend.dto.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** One point per day (windows up to 60 days) or per week starting Monday (longer), zeros included. */
public record ReportTrendResponse(String granularity, List<Point> points) {

    public record Point(LocalDate date, long created, long completed, long cancelled, BigDecimal quotedValue) {
    }
}
