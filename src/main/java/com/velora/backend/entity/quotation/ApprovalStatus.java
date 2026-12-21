package com.velora.backend.entity.quotation;

/**
 * Where a quotation stands on commercial approval. Any edit resets it to NONE, so an approval always refers to
 * exactly the content that was submitted.
 */
public enum ApprovalStatus {
    /** Not yet evaluated since the last edit. */
    NONE,
    /** Evaluated: no exception rule applies, the quotation may be sent. */
    NOT_REQUIRED,
    PENDING,
    APPROVED,
    REJECTED
}
