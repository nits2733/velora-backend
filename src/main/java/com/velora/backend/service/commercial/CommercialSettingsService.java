package com.velora.backend.service.commercial;

import com.velora.backend.aspect.Audited;
import com.velora.backend.dto.commercial.CommercialSettingsResponse;
import com.velora.backend.dto.commercial.UpdateCommercialLimitsRequest;
import com.velora.backend.dto.commercial.UpdatePaymentTermsRequest;
import com.velora.backend.dto.commercial.UpdateQuotationDocumentRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.commercial.CommercialSettings;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.repository.commercial.CommercialSettingsRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The business-controlled commercial values. Nothing here ever invents a number: until someone with the right
 * permission supplies a value it stays null, and {@link #unconfigured} says so in plain words.
 */
@Service
@RequiredArgsConstructor
public class CommercialSettingsService {

    private final CommercialSettingsRepository repository;
    private final UserRepository userRepository;

    /** The single settings row (created empty if, unexpectedly, missing). */
    @Transactional
    public CommercialSettings load() {
        return repository.findById(CommercialSettings.ROW_ID).orElseGet(() -> repository.save(CommercialSettings.builder()
                .id(CommercialSettings.ROW_ID).updatedAt(Instant.now()).build()));
    }

    @Transactional
    public CommercialSettingsResponse get(UserPrincipal actor) {
        if (!actor.hasPermission(Permission.PREPARE_QUOTATIONS) && !actor.hasPermission(Permission.APPROVE_COMMERCIAL_EXCEPTIONS)
                && !actor.hasPermission(Permission.MANAGE_COMMERCIAL_LIMITS) && !actor.hasPermission(Permission.MANAGE_PAYMENT_TERMS)) {
            throw new UnauthorizedActionException("You are not allowed to view commercial settings");
        }
        return toResponse(load());
    }

    @Transactional
    @Audited(action = AuditAction.COMMERCIAL_LIMITS_CHANGED, targetType = "COMMERCIAL_SETTINGS", summary = "Changed the commercial limits")
    public CommercialSettingsResponse updateLimits(UserPrincipal actor, UpdateCommercialLimitsRequest request) {
        require(actor, Permission.MANAGE_COMMERCIAL_LIMITS);
        CommercialSettings s = load();
        s.setMaxDiscountPercent(request.maxDiscountPercent());
        s.setMinMarginPercent(request.minMarginPercent());
        s.setSelfApprovalAllowed(request.selfApprovalAllowed());
        touch(s, actor);
        return toResponse(s);
    }

    @Transactional
    @Audited(action = AuditAction.COMMERCIAL_TERMS_CHANGED, targetType = "COMMERCIAL_SETTINGS", summary = "Changed the standard payment terms")
    public CommercialSettingsResponse updatePaymentTerms(UserPrincipal actor, UpdatePaymentTermsRequest request) {
        require(actor, Permission.MANAGE_PAYMENT_TERMS);
        CommercialSettings s = load();
        s.setStandardPaymentTerms(blankToNull(request.standardPaymentTerms()));
        touch(s, actor);
        return toResponse(s);
    }

    @Transactional
    @Audited(action = AuditAction.QUOTATION_DOCUMENT_CHANGED, targetType = "COMMERCIAL_SETTINGS", summary = "Changed the quotation document details")
    public CommercialSettingsResponse updateDocument(UserPrincipal actor, UpdateQuotationDocumentRequest request) {
        require(actor, Permission.PREPARE_QUOTATIONS);
        CommercialSettings s = load();
        s.setCompanyName(blankToNull(request.companyName()));
        s.setCompanyAddress(blankToNull(request.companyAddress()));
        s.setCompanyPhone(blankToNull(request.companyPhone()));
        s.setCompanyEmail(blankToNull(request.companyEmail()));
        s.setCompanyTaxId(blankToNull(request.companyTaxId()));
        s.setTermsAndConditions(blankToNull(request.termsAndConditions()));
        s.setTaxStatement(blankToNull(request.taxStatement()));
        touch(s, actor);
        return toResponse(s);
    }

    /** Plain-words list of the values the business still has to supply. */
    public static List<String> unconfigured(CommercialSettings s) {
        List<String> missing = new ArrayList<>();
        if (s.getMaxDiscountPercent() == null) {
            missing.add("Maximum discount");
        }
        if (s.getMinMarginPercent() == null) {
            missing.add("Minimum margin");
        }
        if (s.getStandardPaymentTerms() == null || s.getStandardPaymentTerms().isBlank()) {
            missing.add("Standard payment terms");
        }
        if (s.getSelfApprovalAllowed() == null) {
            missing.add("Whether the preparer may approve their own exception (treated as not allowed)");
        }
        return missing;
    }

    private CommercialSettingsResponse toResponse(CommercialSettings s) {
        return new CommercialSettingsResponse(s.getMaxDiscountPercent(), s.getMinMarginPercent(), s.getSelfApprovalAllowed(),
                s.getStandardPaymentTerms(), s.getCompanyName(), s.getCompanyAddress(), s.getCompanyPhone(),
                s.getCompanyEmail(), s.getCompanyTaxId(), s.getTermsAndConditions(), s.getTaxStatement(),
                unconfigured(s), s.getUpdatedAt());
    }

    private void touch(CommercialSettings s, UserPrincipal actor) {
        s.setUpdatedBy(userRepository.getReferenceById(actor.getId()));
        s.setUpdatedAt(Instant.now());
    }

    private static void require(UserPrincipal actor, Permission permission) {
        if (!actor.hasPermission(permission)) {
            throw new UnauthorizedActionException("You do not have permission to do this");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
