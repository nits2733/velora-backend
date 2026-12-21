package com.velora.backend.dto.quotation;

import com.velora.backend.entity.quotation.ApprovalStatus;
import com.velora.backend.entity.quotation.CostCategory;
import com.velora.backend.entity.quotation.QuotationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * The INTERNAL view of a quotation: costing, margin, approval and who did what. Only staff holding the right
 * permission ever receive this; customers get {@link QuotationResponse}. It is also what is frozen into a
 * revision snapshot at dispatch.
 */
public record CommercialQuotationResponse(
        Long id,
        Long bookingId,
        String quotationNumber,
        QuotationStatus status,
        /** One word for the admin screens: DRAFT, PENDING_APPROVAL, APPROVED, REJECTED_BY_DIRECTOR, READY_TO_SEND, SENT, ACCEPTED, REJECTED. */
        String workflowStatus,
        int revision,
        String notes,
        Instant validUntil,
        String paymentTerms,
        String specialTerms,
        BigDecimal marginPercent,
        BigDecimal discountPercent,
        Pricing pricing,
        List<CostLine> costLines,
        List<QuotationLineItemResponse> lineItems,
        BigDecimal customerLinesTotal,
        boolean reconciled,
        BigDecimal reconciliationDifference,
        Approval approval,
        /** Reasons approval would be needed if the quotation were submitted now (current content, current limits). */
        List<String> approvalReasonsNow,
        Person preparedBy,
        Person lastEditedBy,
        Instant sentAt,
        Person sentBy,
        String rejectionReason,
        Instant createdAt,
        Instant updatedAt
) {
    public record Pricing(BigDecimal costTotal, BigDecimal listPrice, BigDecimal discountAmount, BigDecimal finalAmount,
                          BigDecimal effectiveMarginPercent) {
    }

    public record CostLine(Long id, CostCategory category, String description, BigDecimal quantity, String unit,
                           BigDecimal unitCost, BigDecimal amount, Long sourceEstimateItemId) {
    }

    public record Person(Long id, String name) {
    }

    public record Approval(ApprovalStatus status, List<String> reasons, Person requestedBy, Instant requestedAt,
                           Person decidedBy, Instant decidedAt, String comment) {
    }
}
