package com.velora.backend.repository.booking;

import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface BookingTimelineEventRepository extends JpaRepository<BookingTimelineEvent, Long> {
    List<BookingTimelineEvent> findByBookingIdOrderByCreatedAtAsc(Long bookingId);

    List<BookingTimelineEvent> findByToStatusInAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            Collection<BookingStatus> toStatuses, Instant from, Instant before);
}
