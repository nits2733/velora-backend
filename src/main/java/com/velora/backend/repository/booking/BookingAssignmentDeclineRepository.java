package com.velora.backend.repository.booking;

import com.velora.backend.entity.booking.BookingAssignmentDecline;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface BookingAssignmentDeclineRepository extends JpaRepository<BookingAssignmentDecline, Long> {

    @EntityGraph(attributePaths = {"professional", "recordedBy"})
    List<BookingAssignmentDecline> findByBookingIdOrderByCreatedAtDesc(Long bookingId);

    List<BookingAssignmentDecline> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant before);
}
