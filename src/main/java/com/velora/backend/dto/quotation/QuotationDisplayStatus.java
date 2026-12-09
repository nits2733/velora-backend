package com.velora.backend.dto.quotation;

/**
 * The status an admin sees. It is the stored status, except that a SENT quotation whose valid-until date has
 * passed reads as EXPIRED. Expiry is derived, not stored: the validity date is informational and the customer
 * can still accept after it, at which point the quotation simply becomes ACCEPTED.
 */
public enum QuotationDisplayStatus {
    DRAFT,
    SENT,
    ACCEPTED,
    REJECTED,
    EXPIRED
}
