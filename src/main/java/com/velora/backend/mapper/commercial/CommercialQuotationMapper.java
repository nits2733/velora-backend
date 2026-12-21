package com.velora.backend.mapper.commercial;

import com.velora.backend.dto.quotation.CommercialQuotationResponse;
import com.velora.backend.dto.quotation.QuotationLineItemResponse;
import com.velora.backend.entity.commercial.CommercialSettings;
import com.velora.backend.entity.quotation.ApprovalStatus;
import com.velora.backend.entity.quotation.LineKind;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.User;
import com.velora.backend.service.commercial.CommercialApprovalPolicy;
import com.velora.backend.service.commercial.QuotationPricing;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/** Builds the INTERNAL view of a quotation. The customer view is {@code QuotationMapper}. */
@Component
public class CommercialQuotationMapper {

    public CommercialQuotationResponse toResponse(Quotation q, CommercialSettings settings) {
        BigDecimal customerLines = q.getLineItems().stream().filter(l -> l.getKind() == LineKind.ITEM)
                .map(l -> l.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal difference = customerLines.subtract(q.getListPrice());
        boolean reconciled = q.getCostTotal().signum() > 0 && difference.signum() == 0;

        QuotationPricing.Result pricing = new QuotationPricing.Result(q.getCostTotal(), q.getListPrice(),
                q.getDiscountAmount(), q.getTotalAmount(), effectiveMargin(q));
        List<String> now = q.getStatus() == QuotationStatus.DRAFT
                ? CommercialApprovalPolicy.reasonsForApproval(pricing, q.getDiscountPercent(), q.getPaymentTerms(),
                q.getSpecialTerms(), settings)
                : List.of();

        return new CommercialQuotationResponse(
                q.getId(), q.getBooking().getId(), number(q.getId()), q.getStatus(), workflow(q), q.getRevision(),
                q.getNotes(), q.getValidUntil(), q.getPaymentTerms(), q.getSpecialTerms(), q.getMarginPercent(),
                q.getDiscountPercent(),
                new CommercialQuotationResponse.Pricing(q.getCostTotal(), q.getListPrice(), q.getDiscountAmount(),
                        q.getTotalAmount(), pricing.effectiveMarginPercent()),
                q.getCostLines().stream().map(c -> new CommercialQuotationResponse.CostLine(c.getId(), c.getCategory(),
                        c.getDescription(), c.getQuantity(), c.getUnit(), c.getUnitCost(), c.getAmount(),
                        c.getSourceEstimateItemId())).toList(),
                q.getLineItems().stream().filter(l -> l.getKind() == LineKind.ITEM)
                        .map(l -> new QuotationLineItemResponse(l.getId(), l.getDescription(), l.getQuantity(),
                                l.getUnit(), l.getUnitPrice(), l.getAmount())).toList(),
                customerLines, reconciled, difference,
                new CommercialQuotationResponse.Approval(q.getApprovalStatus(), reasonsOf(q), person(q.getApprovalRequestedBy()),
                        q.getApprovalRequestedAt(), person(q.getApprovalDecidedBy()), q.getApprovalDecidedAt(),
                        q.getApprovalComment()),
                now, person(q.getPreparedBy()), person(q.getLastEditedBy()), q.getSentAt(), person(q.getSentBy()),
                q.getRejectionReason(), q.getCreatedAt(), q.getUpdatedAt());
    }

    public static String number(Long id) {
        return "QT-" + id;
    }

    static String workflow(Quotation q) {
        if (q.getStatus() != QuotationStatus.DRAFT) {
            return q.getStatus().name();
        }
        ApprovalStatus a = q.getApprovalStatus();
        return switch (a) {
            case PENDING -> "PENDING_APPROVAL";
            case APPROVED -> "APPROVED";
            case REJECTED -> "REJECTED_BY_DIRECTOR";
            case NOT_REQUIRED -> "READY_TO_SEND";
            case NONE -> "DRAFT";
        };
    }

    private static BigDecimal effectiveMargin(Quotation q) {
        if (q.getTotalAmount().signum() == 0 || q.getCostTotal().signum() == 0) {
            return null;
        }
        return q.getTotalAmount().subtract(q.getCostTotal()).multiply(BigDecimal.valueOf(100))
                .divide(q.getTotalAmount(), 2, java.math.RoundingMode.HALF_UP);
    }

    private static List<String> reasonsOf(Quotation q) {
        return q.getApprovalReasons() == null || q.getApprovalReasons().isBlank()
                ? List.of() : Arrays.asList(q.getApprovalReasons().split("\n"));
    }

    private static CommercialQuotationResponse.Person person(User u) {
        return u == null ? null : new CommercialQuotationResponse.Person(u.getId(), u.getFullName());
    }
}
