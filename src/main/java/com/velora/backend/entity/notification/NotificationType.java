package com.velora.backend.entity.notification;

public enum NotificationType {
    BOOKING_SUBMITTED,
    BOOKING_NEW_REQUEST,
    BOOKING_ASSIGNED,
    BOOKING_STATUS_CHANGED,
    BOOKING_CANCELLED,
    QUOTATION_SENT,
    QUOTATION_ACCEPTED,
    QUOTATION_REJECTED,
    /** To admins: a professional signed up and is waiting for approval. */
    PROFESSIONAL_SIGNUP,
    /** To the professional: an admin approved, rejected or suspended their account. */
    PROFESSIONAL_APPROVAL_UPDATED,
    /** To admins: the professional they assigned turned the job down (recorded by an admin); the booking is back in the pool. */
    ASSIGNMENT_DECLINED,
    /** To admins (who have not muted it): an urgent request has waited past the SLA with no professional assigned. */
    URGENT_SLA_BREACHED,
    /** To the customer: a site visit was scheduled, moved, cancelled or completed (date, time, visitor and status only). */
    SITE_VISIT_SCHEDULED,
    SITE_VISIT_RESCHEDULED,
    SITE_VISIT_CANCELLED,
    SITE_VISIT_COMPLETED,
    /** To the visitor (staff): a site visit was assigned to them or changed. */
    SITE_VISIT_ASSIGNED,
    /** To staff who can approve commercial exceptions: a quotation is waiting for their decision. */
    QUOTATION_APPROVAL_REQUESTED,
    /** To the staff member who asked: the Director approved or rejected. */
    QUOTATION_APPROVAL_DECIDED,
    /** To staff who may create projects: a customer accepted a quotation, so a project can now be created. */
    QUOTATION_ACCEPTED_PROJECT_DUE,
    /** To a supervisor: they were made primary or additional supervisor of a project, or removed from one. */
    PROJECT_ASSIGNED,
    PROJECT_UNASSIGNED,
    /** To reviewers: a supervisor submitted or resubmitted a daily report. */
    DAILY_REPORT_SUBMITTED,
    /** To the supervisor: the reviewer asked for a correction to a daily report. */
    DAILY_REPORT_CORRECTION,
    /** To the customer: Admin published a progress update for their project. */
    PROJECT_UPDATE_PUBLISHED,
    /** To the customer: a payment request was sent. */
    PAYMENT_REQUESTED,
    /** To the customer: a payment was confirmed. */
    PAYMENT_CONFIRMED,
    /** To the customer: a recorded payment could not be accepted. */
    PAYMENT_NOT_ACCEPTED,
    /** To Directors: a payment waits for verification. */
    PAYMENT_AWAITING_VERIFICATION,
    /** To the staff member who recorded a payment: the Director decided. */
    PAYMENT_DECIDED
}
