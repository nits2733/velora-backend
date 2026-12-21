package com.velora.backend.entity.commercial;

import com.velora.backend.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The single row of business-controlled commercial values. Every value starts NULL = "not configured": the
 * system never substitutes a default. Limits are set by whoever holds MANAGE_COMMERCIAL_LIMITS, the standard
 * payment terms by MANAGE_PAYMENT_TERMS.
 */
@Entity
@Table(name = "commercial_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CommercialSettings {

    public static final short ROW_ID = 1;

    @Id
    private Short id;

    @Column(name = "max_discount_percent", precision = 5, scale = 2)
    private BigDecimal maxDiscountPercent;

    @Column(name = "min_margin_percent", precision = 5, scale = 2)
    private BigDecimal minMarginPercent;

    /** null (undecided) is treated as false: whoever prepared a quotation cannot approve its exception. */
    @Column(name = "self_approval_allowed")
    private Boolean selfApprovalAllowed;

    @Column(name = "standard_payment_terms", length = 1000)
    private String standardPaymentTerms;

    /** Payments of at least/above this need a Director. null (with a null boundary) = not configured: all do. */
    @Column(name = "payment_verification_threshold", precision = 14, scale = 2)
    private BigDecimal paymentVerificationThreshold;
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_threshold_boundary", length = 12)
    private com.velora.backend.entity.payment.ThresholdBoundary paymentThresholdBoundary;
    @Column(name = "company_name", length = 200)
    private String companyName;

    @Column(name = "company_address", length = 500)
    private String companyAddress;

    @Column(name = "company_phone", length = 40)
    private String companyPhone;

    @Column(name = "company_email", length = 200)
    private String companyEmail;

    @Column(name = "company_tax_id", length = 60)
    private String companyTaxId;

    @Column(name = "terms_and_conditions", columnDefinition = "TEXT")
    private String termsAndConditions;

    @Column(name = "tax_statement", length = 500)
    private String taxStatement;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
