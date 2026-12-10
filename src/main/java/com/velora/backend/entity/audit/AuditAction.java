package com.velora.backend.entity.audit;

import lombok.Getter;

/** What an admin did. {@code label} is what the audit-log filter and rows show. */
@Getter
public enum AuditAction {
    BOOKING_ASSIGNED("Assigned a professional"),
    BOOKING_REASSIGNED("Reassigned a professional"),
    ASSIGNMENT_DECLINE_RECORDED("Recorded an assignment decline"),
    BOOKING_CANCELLED("Cancelled a booking"),
    PROFESSIONAL_APPROVAL("Changed a professional's approval"),
    CUSTOMER_STATUS("Changed a customer's account status"),
    CUSTOMER_FLAG("Flagged or unflagged a customer"),
    CUSTOMER_NOTE("Edited a customer note"),
    CATEGORY_CREATED("Created a category"),
    CATEGORY_UPDATED("Updated a category"),
    CATEGORY_DELETED("Deleted a category"),
    CATEGORY_PORTFOLIO_REASSIGNED("Moved portfolio items to another category"),
    PORTFOLIO_SAVED("Saved a portfolio item"),
    PORTFOLIO_DELETED("Deleted a portfolio item"),
    PORTFOLIO_STATUS("Changed a portfolio item's status"),
    QUOTATION_REMINDER("Sent a quotation reminder"),
    PASSWORD_CHANGED("Changed their password"),
    SESSIONS_REVOKED("Signed out of all devices"),
    PROFILE_UPDATED("Updated their profile"),
    PREFERENCES_UPDATED("Updated notification preferences"),
    OFFER_SAVED("Saved a home offer"),
    OFFER_VISIBILITY("Published or unpublished a home offer"),
    OFFER_DELETED("Deleted a home offer");

    private final String label;

    AuditAction(String label) {
        this.label = label;
    }
}
