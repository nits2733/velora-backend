package com.velora.backend.entity.user;

import lombok.Getter;

/**
 * What a staff member may do. A staff account carries any combination of these (one person can hold several
 * duties); there is no separate login type per job title. Stored by name, so values can be added freely but a
 * stored name must never be renamed or reused for a different meaning.
 * <p>
 * {@code directorLevel} marks the permissions that exist so a commercial or financial exception always needs a
 * second pair of eyes (FRD 7.2): approving a quotation exception, verifying a payment, changing payment terms,
 * changing the commercial limits. They can only be granted by someone who may grant director-level permissions.
 */
@Getter
public enum Permission {

    // --- Staff and access
    MANAGE_STAFF("Manage staff accounts and their duties", Group.ACCESS, false),
    GRANT_DIRECTOR_PERMISSIONS("Grant director-level permissions", Group.ACCESS, true),
    VIEW_AUDIT_LOG("View the audit log", Group.ACCESS, false),

    // --- Customers, enquiries, site visits
    MANAGE_CUSTOMERS("Register and manage customers and their enquiries", Group.CUSTOMERS, false),
    SCHEDULE_SITE_VISITS("Schedule site visits and assign visitors", Group.CUSTOMERS, false),

    // --- Quotations and commercial control
    PROVIDE_ESTIMATE_INPUT("Provide technical and estimate inputs for a quotation", Group.COMMERCIAL, false),
    PREPARE_QUOTATIONS("Prepare, price and send quotations", Group.COMMERCIAL, false),
    APPROVE_COMMERCIAL_EXCEPTIONS("Approve discount, margin and special-terms exceptions", Group.COMMERCIAL, true),
    MANAGE_COMMERCIAL_LIMITS("Change the discount, margin and approval limits", Group.COMMERCIAL, true),

    // --- Projects and site execution
    CREATE_PROJECTS("Create projects and assign supervisors", Group.PROJECTS, false),
    VIEW_ALL_PROJECTS("See every project, not only assigned ones", Group.PROJECTS, false),
    SUPERVISE_PROJECTS("Act as a site supervisor on assigned projects", Group.PROJECTS, false),
    MANAGE_WORKFORCE("Manage worker records and assignments", Group.PROJECTS, false),
    MANAGE_MATERIALS("Manage project materials and supplier quotations", Group.PROJECTS, false),
    REVIEW_DAILY_REPORTS("Review daily reports and publish customer updates", Group.PROJECTS, false),
    MANAGE_DESIGN_DOCUMENTS("Manage drawings, specifications and design approvals", Group.PROJECTS, false),

    // --- Payments and closure
    RECORD_PAYMENTS("Create payment requests and record payments", Group.FINANCE, false),
    VERIFY_PAYMENTS("Verify recorded payments", Group.FINANCE, true),
    MANAGE_PAYMENT_TERMS("Change payment terms or grant credit", Group.FINANCE, true),
    MANAGE_CHANGE_ORDERS("Prepare change orders and record customer approval", Group.FINANCE, false),
    VERIFY_INSPECTIONS("Verify inspections and close projects", Group.FINANCE, false),

    // --- Customer care and content
    MANAGE_COMPLAINTS("Assign and resolve complaints", Group.CARE, false),
    RECEIVE_ESCALATIONS("Receive escalated complaints and project problems", Group.CARE, true),
    MANAGE_SHOWCASE("Manage the design showcase", Group.CARE, false),
    VIEW_REPORTS("View management dashboards and reports", Group.CARE, false);

    public enum Group { ACCESS, CUSTOMERS, COMMERCIAL, PROJECTS, FINANCE, CARE }

    private final String label;
    private final Group group;
    private final boolean directorLevel;

    Permission(String label, Group group, boolean directorLevel) {
        this.label = label;
        this.group = group;
        this.directorLevel = directorLevel;
    }

    /** The Spring Security authority name for this permission, used with {@code hasAuthority(...)}. */
    public String authority() {
        return "PERM_" + name();
    }
}
