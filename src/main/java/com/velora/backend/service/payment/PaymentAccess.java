package com.velora.backend.service.payment;

import com.velora.backend.entity.user.Permission;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.security.UserPrincipal;

/** Who may do what with money. Director-level duties come only from VERIFY_PAYMENTS / MANAGE_PAYMENT_TERMS. */
final class PaymentAccess {
    private PaymentAccess() {
    }

    static boolean canRecord(UserPrincipal a) {
        return a.isInternal() && a.hasPermission(Permission.RECORD_PAYMENTS);
    }

    static boolean canVerify(UserPrincipal a) {
        return a.isInternal() && a.hasPermission(Permission.VERIFY_PAYMENTS);
    }

    /** See requests, payments and history (not proof files). */
    static boolean canRead(UserPrincipal a) {
        return canRecord(a) || canVerify(a) || (a.isInternal() && (a.hasPermission(Permission.CREATE_PROJECTS) || a.hasPermission(Permission.VIEW_ALL_PROJECTS)));
    }

    static void requireRecord(UserPrincipal a) {
        if (!canRecord(a)) {
            throw new UnauthorizedActionException("You may not create payment requests or record payments");
        }
    }

    static void requireVerify(UserPrincipal a) {
        if (!canVerify(a)) {
            throw new UnauthorizedActionException("Only a Director may verify payments");
        }
    }

    static void requireRead(UserPrincipal a) {
        if (!canRead(a)) {
            throw new UnauthorizedActionException("You may not view payments");
        }
    }
}
