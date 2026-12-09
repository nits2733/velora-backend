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
    PROFESSIONAL_APPROVAL_UPDATED
}
