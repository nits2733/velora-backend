package com.velora.backend.dto.booking;

import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.RequestType;

import java.time.Instant;
import java.util.List;

/**
 * What the admin's all-bookings list can be narrowed by. Every field is optional; {@code null}
 * (or an empty list) means "don't filter on this". {@code createdBefore} is exclusive.
 */
public record AdminBookingFilter(
        List<BookingStatus> statuses,
        RequestType requestType,
        Long categoryId,
        String city,
        Boolean urgent,
        Boolean assigned,
        Long professionalId,
        Long customerId,
        Instant createdFrom,
        Instant createdBefore,
        String search
) {
}
