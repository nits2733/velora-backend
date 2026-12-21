package com.velora.backend.dto.booking;

import com.velora.backend.entity.booking.BookingTimeline;
import com.velora.backend.entity.booking.RequestType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * requestType distinguishes a Full Home Services project from a standalone
 * Individual Service request - see BookingService.createBooking for the rules this
 * drives. Every booking starts in PENDING_ASSIGNMENT - Velora (an admin) always
 * assigns the professional; a customer never names one directly.
 * categoryId/preferredStyle/budgetMin/budgetMax/location feed
 * ProfessionalMatchingService's scoring and are required for INDIVIDUAL_SERVICE.
 * inspirationImageUrls are optional moodboard/reference photos uploaded via
 * POST /api/uploads beforehand. portfolioItemId is the design the customer picked in Explore (optional): the admin
 * sees it on the request, and it must be an ACTIVE design.
 */
public record BookingRequest(
        @NotNull RequestType requestType,
        @NotNull @Future Instant scheduledAt,
        @Size(max = 4000) String notes,
        Long categoryId,
        @Size(max = 100) String preferredStyle,
        @DecimalMin("0") @jakarta.validation.constraints.Digits(integer = 10, fraction = 2) BigDecimal budgetMin,
        @DecimalMin("0") @jakarta.validation.constraints.Digits(integer = 10, fraction = 2) BigDecimal budgetMax,
        BookingTimeline preferredTimeline,
        @Size(max = 150) String location,
        @Size(max = 10) List<@Size(max = 1000) String> inspirationImageUrls,
        Boolean urgent,
        Long portfolioItemId,
        /** Optional; when absent the city is derived from {@code location}. */
        @Size(max = 80) String city
) {

    /** The shape before a request could carry a city. */
    public BookingRequest(RequestType requestType, Instant scheduledAt, String notes, Long categoryId,
                          String preferredStyle, BigDecimal budgetMin, BigDecimal budgetMax,
                          BookingTimeline preferredTimeline, String location, List<String> inspirationImageUrls,
                          Boolean urgent, Long portfolioItemId) {
        this(requestType, scheduledAt, notes, categoryId, preferredStyle, budgetMin, budgetMax, preferredTimeline,
                location, inspirationImageUrls, urgent, portfolioItemId, null);
    }

    /** The shape before a request could point at a design. */
    public BookingRequest(RequestType requestType, Instant scheduledAt, String notes, Long categoryId,
                          String preferredStyle, BigDecimal budgetMin, BigDecimal budgetMax,
                          BookingTimeline preferredTimeline, String location, List<String> inspirationImageUrls,
                          Boolean urgent) {
        this(requestType, scheduledAt, notes, categoryId, preferredStyle, budgetMin, budgetMax, preferredTimeline,
                location, inspirationImageUrls, urgent, null, null);

    }
}
