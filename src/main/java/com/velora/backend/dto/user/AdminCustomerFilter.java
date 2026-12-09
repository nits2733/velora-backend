package com.velora.backend.dto.user;

import java.math.BigDecimal;

/**
 * Everything the customers list can be narrowed by and ordered with. All optional. {@code sortBy} is
 * createdAt (default), fullName, bookingCount, totalSpend or lastBookingAt; {@code ascending} flips it.
 */
public record AdminCustomerFilter(
        String search,
        String city,
        CustomerStatus status,
        CustomerSegment segment,
        BigDecimal minSpend,
        Integer minBookings,
        String sortBy,
        boolean ascending
) {
}
