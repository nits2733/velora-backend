package com.velora.backend.repository.booking;

import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.booking.TimelineEventType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface BookingTimelineEventRepository extends JpaRepository<BookingTimelineEvent, Long> {
    List<BookingTimelineEvent> findByBookingIdOrderByCreatedAtAsc(Long bookingId);

    List<BookingTimelineEvent> findByEventTypeAndCreatedAtGreaterThanEqual(TimelineEventType eventType, Instant from);

    List<BookingTimelineEvent> findByBookingIdInAndEventType(Collection<Long> bookingIds, TimelineEventType eventType);

    List<BookingTimelineEvent> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    List<BookingTimelineEvent> findByEventTypeIn(Collection<TimelineEventType> eventTypes);

    List<BookingTimelineEvent> findByToStatusInAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            Collection<BookingStatus> toStatuses, Instant from, Instant before);
}
