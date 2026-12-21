package com.velora.backend.service.project;

import com.velora.backend.entity.user.Permission;
import com.velora.backend.security.UserPrincipal;

/** Who may do what with projects, in one place. Supervisors are limited to projects they are assigned to. */
final class ProjectAccess {

    private ProjectAccess() {
    }

    /** Create projects, assign supervisors, change dates, start/hold/cancel. */
    static boolean manages(UserPrincipal a) {
        return a.isInternal() && a.hasPermission(Permission.CREATE_PROJECTS);
    }

    static boolean seesAll(UserPrincipal a) {
        return manages(a) || (a.isInternal() && a.hasPermission(Permission.VIEW_ALL_PROJECTS));
    }

    static boolean isSupervisor(UserPrincipal a) {
        return a.isInternal() && a.hasPermission(Permission.SUPERVISE_PROJECTS);
    }

    /** Prices of the accepted quotation are only for staff who work with commercial data. */
    static boolean commercial(UserPrincipal a) {
        return a.isInternal() && (a.hasPermission(Permission.CREATE_PROJECTS) || a.hasPermission(Permission.PREPARE_QUOTATIONS)
                || a.hasPermission(Permission.APPROVE_COMMERCIAL_EXCEPTIONS));
    }
}
