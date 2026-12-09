package com.velora.backend.dto.user;

/** The quick-filter pills on the customers list. */
public enum CustomerSegment {
    /** Two or more bookings. */
    REPEAT,
    /** Total spend at or above {@code minSpend} (default 100000). */
    HIGH_VALUE,
    /** Flagged for review by an admin. */
    FLAGGED
}
