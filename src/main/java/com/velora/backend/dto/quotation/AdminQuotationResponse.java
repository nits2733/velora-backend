package com.velora.backend.dto.quotation;

import com.velora.backend.entity.quotation.QuotationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A quotation as the admin sees it: flat, with both people and the booking context. One shape for list rows
 * and the detail panel; the last three fields are filled only on the detail.
 *
 * <ul>
 *   <li>{@code status} is what is stored; {@code displayStatus} also has EXPIRED (a SENT quotation past its
 *       {@code validUntil}).</li>
 *   <li>{@code sentAt} and {@code respondedAt} come from the booking timeline (null for old quotations that
 *       predate it). {@code viewedAt} is the first time the customer opened it.</li>
 *   <li>{@code daysSinceSent} is whole days since it was sent, for SENT and EXPIRED quotations.
 *       {@code unanswered} is true for a SENT (not expired) quotation sent at least the "unanswered" number
 *       of days ago - 3 unless the caller said otherwise.</li>
 *   <li>The total is the sum of the line items. No tax is stored, so there is no subtotal/GST split.</li>
 * </ul>
 */
public record AdminQuotationResponse(
        Long id,
        Long bookingId,
        QuotationStatus status,
        QuotationDisplayStatus displayStatus,
        BigDecimal totalAmount,
        Instant createdAt,
        Instant sentAt,
        Instant viewedAt,
        Instant respondedAt,
        Instant validUntil,
        Instant lastReminderAt,
        Long daysSinceSent,
        boolean unanswered,
        Long customerId,
        String customerName,
        Long professionalId,
        String professionalName,
        String categoryName,
        String location,
        String rejectionReason,
        String notes,
        // --- detail only ---
        List<QuotationLineItemResponse> lineItems,
        BigDecimal professionalRating,
        String professionalSpecialization
) {
}
