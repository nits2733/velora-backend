package com.velora.backend.dto.user;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A customer as the admin sees them: contact details the booking views deliberately leave out, plus what
 * Velora knows about them. One shape for the list rows, the detail panel and the batch lookup.
 *
 * <ul>
 *   <li>{@code city}: the location of the customer's most recent booking that has one (customers have no
 *       profile city); absent for a customer who has never booked.</li>
 *   <li>{@code bookingCount}: every booking, whatever its status; {@code cancellationCount} is the cancelled
 *       ones among them.</li>
 *   <li>{@code totalSpend}: the sum of ACCEPTED quotation totals on bookings that are not cancelled.</li>
 *   <li>{@code status}: SUSPENDED, else FLAGGED, else ACTIVE. {@code flagReason} / {@code suspensionReason}
 *       are the admin's reasons while the matching state is on.</li>
 * </ul>
 */
public record AdminCustomerResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        boolean emailVerified,
        Instant createdAt,
        String city,
        long bookingCount,
        long cancellationCount,
        long reviewCount,
        BigDecimal totalSpend,
        Instant lastBookingAt,
        CustomerStatus status,
        boolean flagged,
        String flagReason,
        String suspensionReason,
        String note,
        Instant noteUpdatedAt
) {
}
