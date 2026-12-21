package com.velora.backend.service.commercial;

import com.velora.backend.entity.commercial.CommercialSettings;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Decides whether a quotation needs a Director's approval. The confirmed triggers are exactly three: a discount
 * above the limit, a margin below the limit, and special payment terms / credit. A high total is NOT a trigger.
 * <p>
 * Fail closed: when a limit that a quotation needs checking against has not been configured, the quotation
 * cannot be shown to be within limits, so it needs approval. Nothing here supplies a default limit.
 */
public final class CommercialApprovalPolicy {

    private CommercialApprovalPolicy() {
    }

    /** @return the reasons approval is needed; empty means the quotation may go to the customer without it */
    public static List<String> reasonsForApproval(QuotationPricing.Result pricing, BigDecimal discountPercent,
                                                  String paymentTerms, String specialTerms,
                                                  CommercialSettings settings) {
        List<String> reasons = new ArrayList<>();
        BigDecimal discount = discountPercent == null ? BigDecimal.ZERO : discountPercent;

        if (discount.signum() > 0) {
            if (settings.getMaxDiscountPercent() == null) {
                reasons.add("A discount is applied but the maximum discount has not been configured");
            } else if (discount.compareTo(settings.getMaxDiscountPercent()) > 0) {
                reasons.add("Discount " + plain(discount) + "% is above the " + plain(settings.getMaxDiscountPercent())
                        + "% limit");
            }
        }

        if (settings.getMinMarginPercent() == null) {
            reasons.add("The minimum margin has not been configured, so the margin cannot be verified");
        } else if (pricing.effectiveMarginPercent() == null) {
            reasons.add("There is no costing, so the margin cannot be verified");
        } else if (pricing.effectiveMarginPercent().compareTo(settings.getMinMarginPercent()) < 0) {
            reasons.add("Margin " + plain(pricing.effectiveMarginPercent()) + "% is below the "
                    + plain(settings.getMinMarginPercent()) + "% minimum");
        }

        if (specialTerms != null && !specialTerms.isBlank()) {
            reasons.add("Special terms, credit or an unusual commitment is proposed");
        }
        if (paymentTerms != null && !paymentTerms.isBlank() && !paymentTerms.trim().equals(standard(settings))) {
            reasons.add(standard(settings) == null
                    ? "Payment terms are proposed but no standard payment terms are configured"
                    : "Payment terms differ from the standard terms");
        }
        return reasons;
    }

    private static String standard(CommercialSettings s) {
        String t = s.getStandardPaymentTerms();
        return t == null || t.isBlank() ? null : t.trim();
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
