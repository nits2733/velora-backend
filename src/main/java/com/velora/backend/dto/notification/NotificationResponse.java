package com.velora.backend.dto.notification;

import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.notification.NotificationType;

import java.time.Instant;

/**
 * One inbox row. The booking-derived fields (urgent .. slaDueAt) are read from the related booking at request time
 * and are null/false when the notification has no booking (or it was deleted).
 */
public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String body,
        Long relatedBookingId,
        boolean read,
        Instant createdAt,
        /** "GRV-2034" for the related booking. */
        String bookingRef,
        boolean urgent,
        String categoryName,
        BookingStatus bookingStatus,
        /** Urgent bookings still waiting for a professional: when the dispatch window closes. Otherwise null. */
        Instant slaDueAt,
        /** Only on ASSIGNMENT_DECLINED. */
        String declineReason
) {
}
