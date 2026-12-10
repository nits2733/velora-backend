package com.velora.backend.entity.booking;

/** Why a booking was cancelled, as a code the Reports page can count. The free-text reason stays alongside it. */
public enum CancellationReasonCode {
    PRICE_MISMATCH,
    CUSTOMER_RESCHEDULED,
    TECH_UNAVAILABLE,
    DUPLICATE,
    OTHER,
    /** Cancelled before reason codes existed. */
    UNKNOWN
}
