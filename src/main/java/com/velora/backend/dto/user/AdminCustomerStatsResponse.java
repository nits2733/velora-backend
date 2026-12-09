package com.velora.backend.dto.user;

/**
 * The customers screen's headline cards. "This month" is the calendar month so far in the requested time
 * zone. {@code newPrevMonth} counts the same number of days from the start of last month, so month-on-month
 * compares like with like instead of a part-month with a whole one. {@code activeThisMonth} is customers
 * with at least one booking created this month. Deleted (anonymised) accounts are not counted anywhere.
 */
public record AdminCustomerStatsResponse(
        long totalCustomers,
        long newThisMonth,
        long newPrevMonth,
        long activeThisMonth,
        long repeatClients,
        long flaggedCount,
        long suspendedCount
) {
}
