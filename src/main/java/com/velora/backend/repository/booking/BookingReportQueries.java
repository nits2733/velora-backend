package com.velora.backend.repository.booking;

import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.CancelledBy;
import com.velora.backend.entity.booking.CancellationReasonCode;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.quotation.QuotationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Narrow, column-only reads for the admin Reports page (Criteria API, no entities loaded, no native SQL). Every
 * window is {@code [from, before)}; the {@link Filter} narrows by the booking's category (a top-level category
 * includes its sub-categories), city ({@code "Unknown"} = no city) and request type. The page does its arithmetic
 * on these rows, so every section of one request is cut from the same data.
 */
public interface BookingReportQueries {

    record Filter(Long categoryId, String city, RequestType requestType) {
        public static Filter none() {
            return new Filter(null, null, null);
        }
    }

    /** One booking created in the window. {@code categoryId/Name} is the booking's own category, {@code parent*} its parent (if any). */
    record BookingFact(Long id, Long customerId, Instant createdAt, BookingStatus status, RequestType requestType,
                       boolean urgent, Long categoryId, String categoryName, Long parentId, String parentName,
                       String city, Long professionalId) {
    }

    /** The first time a milestone happened for a booking created in the window. */
    record Milestone(Long bookingId, TimelineEventType type, BookingStatus toStatus, Instant firstAt) {
    }

    record EventFact(Long bookingId, TimelineEventType type, BookingStatus toStatus, Instant at,
                     CancellationReasonCode reasonCode, CancelledBy cancelledBy) {
    }

    /** A quotation that was sent in the window, with what is known about its outcome. */
    record QuotationFact(Long bookingId, QuotationStatus status, BigDecimal amount, Instant validUntil,
                         Instant viewedAt, Instant sentAt, Instant decidedAt) {
    }

    /** How many distinct bookings had an ASSIGNED or COMPLETED event in the window for this professional and category. */
    record JobCount(Long professionalId, Long categoryId, String categoryName, Long parentId, String parentName,
                    TimelineEventType type, long count) {
    }

    List<BookingFact> bookingFacts(Instant from, Instant before, Filter filter);

    /** ASSIGNED, CONFIRMED and COMPLETED milestones of the bookings created in the window. */
    List<Milestone> milestones(Instant from, Instant before, Filter filter);

    /** Events of {@code types} that happened in the window, on bookings matching the filter (whenever they were created). */
    List<EventFact> eventFacts(Collection<TimelineEventType> types, Instant from, Instant before, Filter filter);

    List<QuotationFact> quotationFacts(Instant from, Instant before, Filter filter);

    /** Every customer who booked before {@code before}: ids only. */
    Set<Long> customerIdsBefore(Instant before);

    List<JobCount> jobCounts(Instant from, Instant before, Filter filter);
}
