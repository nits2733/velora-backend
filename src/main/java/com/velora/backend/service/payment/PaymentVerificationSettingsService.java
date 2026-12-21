package com.velora.backend.service.payment;

import com.velora.backend.dto.payment.UpdateVerificationSettingsRequest;
import com.velora.backend.dto.payment.VerificationSettingsResponse;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.commercial.CommercialSettings;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.repository.commercial.CommercialSettingsRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Director-controlled amount above which a payment needs Director verification. Never defaulted: while unset,
 * every payment waits for a Director. Boundary behaviour (strictly above vs at-or-above) is chosen explicitly.
 */
@Service
@RequiredArgsConstructor
public class PaymentVerificationSettingsService {

    private final CommercialSettingsRepository repository;
    private final AuditLogService auditLogService;

    @Transactional
    public VerificationSettingsResponse get(UserPrincipal actor) {
        if (!PaymentAccess.canRead(actor) && !actor.hasPermission(Permission.MANAGE_PAYMENT_TERMS)) {
            throw new UnauthorizedActionException("You may not view payment settings");
        }
        return toResponse(load());
    }

    @Transactional
    public VerificationSettingsResponse update(UserPrincipal actor, UpdateVerificationSettingsRequest in) {
        if (!actor.isInternal() || !actor.hasPermission(Permission.MANAGE_PAYMENT_TERMS)) {
            throw new UnauthorizedActionException("Only a Director may change the verification threshold");
        }
        if ((in.threshold() == null) != (in.boundary() == null)) {
            throw new IllegalArgumentException("Give both the threshold and the boundary, or neither to clear them");
        }
        CommercialSettings s = load();
        if (in.threshold() != null) {
            if (in.threshold().signum() < 0) {
                throw new IllegalArgumentException("Threshold cannot be negative");
            }
            s.setPaymentVerificationThreshold(scaled(in.threshold()));
        } else {
            s.setPaymentVerificationThreshold(null);
        }
        s.setPaymentThresholdBoundary(in.boundary());
        s.setUpdatedAt(Instant.now());
        auditLogService.record(AuditAction.PAYMENT_THRESHOLD_CHANGED, "COMMERCIAL_SETTINGS", (long) CommercialSettings.ROW_ID,
                in.threshold() == null ? "Cleared the payment-verification threshold" : "Set the payment-verification threshold to " + in.threshold().toPlainString()
                        + " (" + in.boundary() + ")");
        return toResponse(s);
    }

    private static java.math.BigDecimal scaled(java.math.BigDecimal v) {
        try {
            java.math.BigDecimal r = v.setScale(2, java.math.RoundingMode.UNNECESSARY);
            if (r.compareTo(PaymentRules.MAX_AMOUNT) > 0) {
                throw new IllegalArgumentException("Threshold is too large");
            }
            return r;
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Threshold can have at most 2 decimals");
        }
    }

    private CommercialSettings load() {
        return repository.findById(CommercialSettings.ROW_ID).orElseGet(() -> repository.save(CommercialSettings.builder()
                .id(CommercialSettings.ROW_ID).updatedAt(Instant.now()).build()));
    }

    private static VerificationSettingsResponse toResponse(CommercialSettings s) {
        return new VerificationSettingsResponse(s.getPaymentVerificationThreshold(), s.getPaymentThresholdBoundary(), s.getPaymentVerificationThreshold() != null);
    }
}
