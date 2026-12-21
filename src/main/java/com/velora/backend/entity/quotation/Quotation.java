package com.velora.backend.entity.quotation;

import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.user.User;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "quotations")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Quotation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false, unique = true)
    private Booking booking;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuotationStatus status;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(length = 2000)
    private String notes;

    /** Optional, written by the customer when declining. Visible to both participants. */
    @Column(name = "rejection_reason", length = 300)
    private String rejectionReason;

    /** Until when the prices hold. Informational: acceptance is not blocked after this date. */
    @Column(name = "valid_until")
    private Instant validUntil;

    /** First time the customer opened it; null until then. Set when they fetch the quotation. */
    @Column(name = "viewed_at")
    private Instant viewedAt;

    /** When an admin last sent the customer a follow-up reminder; null if never. */
    @Column(name = "last_reminder_at")
    private Instant lastReminderAt;

    @Builder.Default
    @OneToMany(mappedBy = "quotation", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<QuotationLineItem> lineItems = new ArrayList<>();

    // ---- Admin-owned commercial model. Everything below is INTERNAL; the customer response never maps these. ----

    /** Current revision. It rises each time a sent quotation is reopened for changes. */
    @Builder.Default
    @Column(nullable = false)
    private int revision = 1;

    /** Target gross margin on the selling price, in percent (list price = cost / (1 - margin)). */
    @Column(name = "margin_percent", precision = 5, scale = 2)
    private BigDecimal marginPercent;

    @Builder.Default
    @Column(name = "discount_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal discountPercent = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "cost_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal costTotal = BigDecimal.ZERO;

    /** Price before discount. */
    @Builder.Default
    @Column(name = "list_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal listPrice = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    /** Shown to the customer. Differing from the standard terms needs Director approval. */
    @Column(name = "payment_terms", length = 1000)
    private String paymentTerms;

    /** Credit or any unusual commitment. Internal note; any text here needs Director approval. */
    @Column(name = "special_terms", length = 1000)
    private String specialTerms;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 20)
    private ApprovalStatus approvalStatus = ApprovalStatus.NONE;

    @Column(name = "approval_reasons", length = 2000)
    private String approvalReasons;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approval_requested_by")
    private User approvalRequestedBy;

    @Column(name = "approval_requested_at")
    private Instant approvalRequestedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approval_decided_by")
    private User approvalDecidedBy;

    @Column(name = "approval_decided_at")
    private Instant approvalDecidedAt;

    @Column(name = "approval_comment", length = 1000)
    private String approvalComment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prepared_by")
    private User preparedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_edited_by")
    private User lastEditedBy;

    @Column(name = "sent_at")
    private Instant sentAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sent_by")
    private User sentBy;

    @Builder.Default
    @OneToMany(mappedBy = "quotation", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<QuotationCostLine> costLines = new ArrayList<>();

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
