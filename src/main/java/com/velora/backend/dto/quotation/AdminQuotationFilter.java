package com.velora.backend.dto.quotation;

import java.time.LocalDate;

/**
 * What the admin quotations list can be narrowed by. All optional. {@code status} is the display status
 * (so SENT excludes the expired ones and EXPIRED has its own). {@code unanswered} keeps only quotations still
 * waiting for an answer after {@code unansweredDays} (default 3). {@code from}/{@code to} are created dates,
 * inclusive, in {@code zone}. {@code sortBy}: createdAt (default), totalAmount, validUntil, sentAt or
 * unansweredFirst - the longest-waiting unanswered quotations first, then everything else newest first.
 */
public record AdminQuotationFilter(
        QuotationDisplayStatus status,
        boolean unanswered,
        Integer unansweredDays,
        String search,
        Long professionalId,
        Long customerId,
        Long bookingId,
        LocalDate from,
        LocalDate to,
        String zone,
        String sortBy,
        boolean ascending
) {
}
