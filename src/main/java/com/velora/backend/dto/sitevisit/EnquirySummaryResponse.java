package com.velora.backend.dto.sitevisit;

import com.velora.backend.entity.booking.BookingStatus;

/** Just enough of an enquiry for the person scheduling a visit to confirm they picked the right one. */
public record EnquirySummaryResponse(
        Long bookingId,
        String customerName,
        String customerPhone,
        String categoryName,
        String location,
        BookingStatus status
) {
}
