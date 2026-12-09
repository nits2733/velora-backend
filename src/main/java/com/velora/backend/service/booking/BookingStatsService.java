package com.velora.backend.service.booking;

import com.velora.backend.dto.booking.DailyRequestStats;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class BookingStatsService {

    /** A chart wants weeks or months, not years; the cap also bounds how many rows one call reads. */
    static final int MAX_DAYS = 180;

    private final BookingRepository bookingRepository;
    private final BookingTimelineEventRepository timelineEventRepository;

    /**
     * Day-by-day activity for {@code from..to} inclusive, with a row for every day (zeros included) so
     * a chart needs no gap-filling. "Completed" and "cancelled" are counted on the day the transition
     * happened - read from the timeline - not on the booking's last-updated time, which moves whenever
     * the booking is touched for any reason. Days are cut in {@code zone}, the admin's own time zone.
     */
    @Transactional(readOnly = true)
    public List<DailyRequestStats> requestsByDay(LocalDate from, LocalDate to, String zone) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("'to' must not be before 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new IllegalArgumentException("The range can be at most " + MAX_DAYS + " days");
        }
        ZoneId zoneId = parseZone(zone);
        Instant start = from.atStartOfDay(zoneId).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zoneId).toInstant();

        Map<LocalDate, long[]> perDay = new HashMap<>();
        bookingRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(start, end)
                .forEach(booking -> bucket(perDay, booking.getCreatedAt(), zoneId)[0]++);
        timelineEventRepository.findByToStatusInAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        List.of(BookingStatus.COMPLETED, BookingStatus.CANCELLED), start, end)
                .forEach(event -> bucket(perDay, event.getCreatedAt(), zoneId)
                        [event.getToStatus() == BookingStatus.COMPLETED ? 1 : 2]++);

        List<DailyRequestStats> days = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            long[] counts = perDay.getOrDefault(day, new long[3]);
            days.add(new DailyRequestStats(day, counts[0], counts[1], counts[2]));
        }
        return days;
    }

    private static long[] bucket(Map<LocalDate, long[]> perDay, Instant at, ZoneId zone) {
        return perDay.computeIfAbsent(at.atZone(zone).toLocalDate(), day -> new long[3]);
    }

    private static ZoneId parseZone(String zone) {
        try {
            return zone == null || zone.isBlank() ? ZoneId.of("UTC") : ZoneId.of(zone.trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + zone);
        }
    }
}
