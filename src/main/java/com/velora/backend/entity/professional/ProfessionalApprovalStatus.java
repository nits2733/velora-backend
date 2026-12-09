package com.velora.backend.entity.professional;

/**
 * Whether Velora has vetted a professional. Only {@link #APPROVED} professionals appear in assignment
 * recommendations or can be assigned a booking.
 */
public enum ProfessionalApprovalStatus {
    /** Just signed up; waiting for an admin. */
    PENDING,
    APPROVED,
    /** Turned down at sign-up; the reason is kept in {@code approvalNote}. */
    REJECTED,
    /** Was approved, then taken off the roster; the reason is kept in {@code approvalNote}. */
    SUSPENDED
}
