package com.velora.backend.dto.review;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Review headline numbers. {@code total}, {@code average}, {@code distribution} and {@code lowRatingCount} cover
 * the {@code from}..{@code to} window (all time when none is given). {@code average} is omitted when there are no
 * reviews. {@code positive} is the share of 4-5 star reviews over the last 30 days. {@code monthOverMonth} compares
 * the average of the current calendar month with the previous one; its {@code change} is omitted unless both
 * months have reviews. Calendar months and "last 30 days" are taken in the request's {@code zone}.
 */
public record AdminReviewSummaryResponse(
        LocalDate from,
        LocalDate to,
        long total,
        BigDecimal average,
        List<StarCount> distribution,
        long lowRatingCount,
        Positive positive,
        MonthOverMonth monthOverMonth
) {

    /** How many reviews have exactly this many stars; the list always has five entries, 5 down to 1. */
    public record StarCount(int rating, long count) {
    }

    /** 4-5 star reviews over the last {@code days} days: {@code percent} (one decimal) is omitted with no reviews. */
    public record Positive(int days, long positiveCount, long total, BigDecimal percent) {
    }

    public record MonthOverMonth(BigDecimal thisMonthAverage, long thisMonthCount,
                                 BigDecimal previousMonthAverage, long previousMonthCount, BigDecimal change) {
    }
}
