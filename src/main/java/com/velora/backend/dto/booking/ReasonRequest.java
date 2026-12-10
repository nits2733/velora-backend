package com.velora.backend.dto.booking;

import com.velora.backend.entity.booking.CancellationReasonCode;
import jakarta.validation.constraints.Size;

/**
 * Optional body for cancelling a booking or declining a quotation. The whole body may be omitted,
 * and a blank reason is stored as no reason. {@code reasonCode} is used by cancellation only (reports count it);
 * when it is missing a cancellation is recorded as OTHER, and UNKNOWN cannot be sent.
 */
public record ReasonRequest(
        @Size(max = 300) String reason,
        CancellationReasonCode reasonCode
) {

    public ReasonRequest(String reason) {
        this(reason, null);
    }
}
