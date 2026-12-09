package com.velora.backend.service.booking;

import com.velora.backend.dto.booking.DailyRequestStats;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingStatsServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private BookingTimelineEventRepository timelineEventRepository;
    @InjectMocks private BookingStatsService service;

    private static Booking createdAt(String instant) {
        return Booking.builder().createdAt(Instant.parse(instant)).build();
    }

    private static BookingTimelineEvent transition(BookingStatus to, String instant) {
        return BookingTimelineEvent.builder().toStatus(to).createdAt(Instant.parse(instant)).build();
    }

    @Test
    void everyDayInTheRangeGetsARowEvenWhenNothingHappened() {
        List<DailyRequestStats> days = service.requestsByDay(
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-03"), null);

        assertThat(days).extracting(DailyRequestStats::date)
                .containsExactly(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-03"));
        assertThat(days).allSatisfy(d -> assertThat(d.created() + d.completed() + d.cancelled()).isZero());
    }

    @Test
    void createdCompletedAndCancelledAreCountedOnTheirOwnDays() {
        when(bookingRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any())).thenReturn(List.of(
                createdAt("2026-12-01T05:00:00Z"), createdAt("2026-12-01T20:00:00Z"), createdAt("2026-12-02T01:00:00Z")));
        when(timelineEventRepository.findByToStatusInAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                anyCollection(), any(), any())).thenReturn(List.of(
                transition(BookingStatus.COMPLETED, "2026-12-02T10:00:00Z"),
                transition(BookingStatus.CANCELLED, "2026-12-02T11:00:00Z"),
                transition(BookingStatus.CANCELLED, "2026-12-03T11:00:00Z")));

        List<DailyRequestStats> days = service.requestsByDay(
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-03"), "UTC");

        assertThat(days.get(0)).isEqualTo(new DailyRequestStats(LocalDate.parse("2026-12-01"), 2, 0, 0));
        assertThat(days.get(1)).isEqualTo(new DailyRequestStats(LocalDate.parse("2026-12-02"), 1, 1, 1));
        assertThat(days.get(2)).isEqualTo(new DailyRequestStats(LocalDate.parse("2026-12-03"), 0, 0, 1));
    }

    @Test
    void daysAreCutInTheRequestedTimeZone() {
        // 20:00Z on the 1st is already 01:30 on the 2nd in India.
        when(bookingRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any()))
                .thenReturn(List.of(createdAt("2026-12-01T20:00:00Z")));

        List<DailyRequestStats> days = service.requestsByDay(
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-02"), "Asia/Kolkata");

        assertThat(days.get(0).created()).isZero();
        assertThat(days.get(1).created()).isEqualTo(1);
        // The query window starts at midnight of the first day in that zone: 2026-11-30T18:30Z.
        verify(bookingRepository).findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                eq(Instant.parse("2026-11-30T18:30:00Z")), eq(Instant.parse("2026-12-02T18:30:00Z")));
    }

    @Test
    void aBackwardsOrOversizedRangeAndAnUnknownZoneAreRejected() {
        assertThatThrownBy(() -> service.requestsByDay(LocalDate.parse("2026-12-05"), LocalDate.parse("2026-12-01"), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.requestsByDay(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("180");
        assertThatThrownBy(() -> service.requestsByDay(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-02"), "Mars/Base"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("time zone");
    }

    @Test
    void exactlyTheMaximumNumberOfDaysIsAllowed() {
        LocalDate from = LocalDate.parse("2026-01-01");

        assertThat(service.requestsByDay(from, from.plusDays(BookingStatsService.MAX_DAYS - 1), null))
                .hasSize(BookingStatsService.MAX_DAYS);
    }
}
