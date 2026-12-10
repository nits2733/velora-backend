package com.velora.backend.dto.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReportOverviewResponse(
        LocalDate from,
        LocalDate to,
        LocalDate previousFrom,
        LocalDate previousTo,
        Kpis kpis,
        Funnel funnel,
        TimeToAssign timeToAssign
) {

    public record Kpis(ReportKpi customerRepeatRate, ReportKpi quotationAcceptanceRate, ReportKpi avgQuotationValue,
                       ReportKpi medianTimeToAssignMinutes) {
    }

    /** A cohort: bookings created in the window and how far each got. The percents are of {@code submitted}. */
    public record Funnel(long submitted, long assigned, long confirmed, long completed, BigDecimal assignedPercent,
                         BigDecimal confirmedPercent, BigDecimal completedPercent, BigDecimal overallConversionPercent) {
    }

    public record TimeToAssign(long sampleSize, List<Bucket> buckets) {
    }

    public record Bucket(String key, String label, long count, BigDecimal percent) {
    }
}
