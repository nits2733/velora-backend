package com.velora.backend.dto.user;

import java.time.Instant;

/** A customer as the admin sees them: contact details the booking views deliberately leave out. */
public record AdminCustomerResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        Instant createdAt,
        long bookingCount
) {
}
