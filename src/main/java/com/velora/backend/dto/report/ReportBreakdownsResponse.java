package com.velora.backend.dto.report;

import com.velora.backend.entity.booking.CancelledBy;
import com.velora.backend.entity.booking.CancellationReasonCode;
import com.velora.backend.entity.booking.RequestType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Every percent is of {@code total} (bookings created in the window), so the rows plus "Other"/"Unknown" add up to 100. */
public record ReportBreakdownsResponse(
        long total,
        List<CategoryRow> byCategory,
        List<CityRow> byCity,
        Map<RequestType, TypeRow> byType,
        Cancellations cancellations
) {

    /** {@code categoryId} is null for the "Other" and "Uncategorised" rows. Sub-categories roll up to their parent. */
    public record CategoryRow(Long categoryId, String name, long count, BigDecimal percent) {
    }

    /** {@code city} is "Unknown" for bookings with no recognised city and "Other" for the rows beyond the limit. */
    public record CityRow(String city, long count, BigDecimal percent) {
    }

    public record TypeRow(long count, BigDecimal percent) {
    }

    /** Cancellations that happened in the window (not of the bookings created in it); percents are of {@code total}. */
    public record Cancellations(long total, List<ReasonRow> byReason, Map<CancelledBy, Long> byCancelledBy) {
    }

    public record ReasonRow(CancellationReasonCode code, long count, BigDecimal percent) {
    }
}
