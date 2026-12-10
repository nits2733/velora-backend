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
    URGENT_SLA_BREACHED
}
