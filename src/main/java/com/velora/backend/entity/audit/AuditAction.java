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
    OFFER_DELETED("Deleted a home offer"),
    STAFF_CREATED("Created a staff account"),
    STAFF_PERMISSIONS_CHANGED("Changed a staff member's permissions"),
    STAFF_STATUS("Changed a staff member's account status"),
    SITE_VISIT_SCHEDULED("Scheduled a site visit"),
    SITE_VISIT_RESCHEDULED("Rescheduled a site visit"),
    SITE_VISIT_CANCELLED("Cancelled a site visit"),
    SITE_VISIT_COMPLETED("Completed a site visit"),
    ESTIMATE_INPUT_SUBMITTED("Submitted a technical estimate input"),
    QUOTATION_CREATED("Created a quotation"),
    QUOTATION_EDITED("Edited a quotation"),
    QUOTATION_APPROVAL_REQUESTED("Requested Director approval for a quotation"),
    QUOTATION_APPROVAL_DECIDED("Decided a quotation approval"),
    QUOTATION_SENT("Sent a quotation to the customer"),
    QUOTATION_REVISED("Reopened a quotation for revision"),
    COMMERCIAL_LIMITS_CHANGED("Changed the commercial limits"),
    COMMERCIAL_TERMS_CHANGED("Changed the standard payment terms"),
    QUOTATION_DOCUMENT_CHANGED("Changed the quotation document details"),
    PROJECT_CREATED("Created a project from an accepted quotation"),
    PROJECT_SUPERVISOR_CHANGED("Assigned, replaced or removed a project supervisor"),
    PROJECT_DETAILS_CHANGED("Changed project details or planned dates"),
    PROJECT_STATUS_CHANGED("Changed a project status"),
    PROJECT_ADVANCE_EXCEPTION("Authorised an exception to the initial payment condition"),
    PROJECT_TASK_CHANGED("Added, changed or removed a project planning task"),
    /** Historical: the worker directory was removed; kept so existing audit rows still load. */
    WORKER_CHANGED("Added or changed a worker record"),
    /** Historical: daily reports were removed; kept so existing audit rows still load. */
    DAILY_REPORT_REVIEWED("Approved a daily report or asked for a correction"),
    CUSTOMER_UPDATE_CHANGED("Created, published or withdrew a customer progress update"),
    PAYMENT_REQUEST_CREATED("Created a payment request"),
    PAYMENT_REQUEST_CHANGED("Edited, dispatched or cancelled a payment request"),
    PAYMENT_RECORDED("Recorded a payment received outside the system"),
    PAYMENT_PROOF_ATTACHED("Attached proof to a payment"),
    PAYMENT_VERIFIED("Verified a payment"),
    PAYMENT_REJECTED("Rejected a payment"),
    PAYMENT_CORRECTED("Withdrew or reversed a payment"),
    PAYMENT_THRESHOLD_CHANGED("Changed the payment-verification threshold");

    private final String label;

    AuditAction(String label) {
        this.label = label;
    }
}
