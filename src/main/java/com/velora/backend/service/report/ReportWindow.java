package com.velora.backend.service.report;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * The inclusive date range of a report, read in {@code zone}, and the equally long range right before it. Every
 * section of one report uses the same instance, so their numbers are cut identically. {@code [start, end)} is the
 * range as instants; {@code to} is inclusive, so {@code end} is the start of the day after it.
 */
public record ReportWindow(LocalDate from, LocalDate to, ZoneId zone, Instant start, Instant end,
                           LocalDate previousFrom, LocalDate previousTo, Instant previousStart, Instant previousEnd) {

    public static final int MAX_DAYS = 366;
    private static final int DEFAULT_DAYS = 30;

    public static ReportWindow of(LocalDate from, LocalDate to, String zone, Instant now) {
        ZoneId zoneId = parseZone(zone);
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException("Give both 'from' and 'to', or neither");
        }
        if (from == null) {
            to = now.atZone(zoneId).toLocalDate();
            from = to.minusDays(DEFAULT_DAYS - 1);
        }
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("'to' must not be before 'from'");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > MAX_DAYS) {
            throw new IllegalArgumentException("The range can be at most " + MAX_DAYS + " days");
        }
        LocalDate previousTo = from.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(days - 1);
        return new ReportWindow(from, to, zoneId, from.atStartOfDay(zoneId).toInstant(),
                to.plusDays(1).atStartOfDay(zoneId).toInstant(), previousFrom, previousTo,
                previousFrom.atStartOfDay(zoneId).toInstant(), previousTo.plusDays(1).atStartOfDay(zoneId).toInstant());
    }

    public long days() {
        return ChronoUnit.DAYS.between(from, to) + 1;
    }

    static ZoneId parseZone(String zone) {
        try {
            return zone == null || zone.isBlank() ? ZoneId.of("UTC") : ZoneId.of(zone.trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + zone);
        }
    }
}
