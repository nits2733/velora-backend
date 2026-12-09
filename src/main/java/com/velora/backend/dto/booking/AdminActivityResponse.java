package com.velora.backend.dto.booking;

import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.TimelineEventType;

import java.time.Instant;

/** One line of the admin activity feed: something that happened to a booking. Key icons on the type and statuses, not the note. */
public record AdminActivityResponse(
        Long id,
        Long bookingId,
        TimelineEventType eventType,
        BookingStatus fromStatus,
        BookingStatus toStatus,
        String note,
        Instant createdAt
) {
}
