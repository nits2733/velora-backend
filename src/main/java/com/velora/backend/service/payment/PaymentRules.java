package com.velora.backend.service.payment;

import com.velora.backend.entity.payment.ThresholdBoundary;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Pure money and verification rules, kept free of persistence so they can be tested exhaustively. */
public final class PaymentRules {

    public static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");

    private PaymentRules() {
    }

    /** A positive amount with at most two decimals, within the column range. Never floating point. */
    public static BigDecimal money(BigDecimal amount, String field) {
        if (amount == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException(field + " must be greater than zero");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(field + " can have at most two decimal places");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException(field + " is too large");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    /**
     * Whether a Director must verify. Unconfigured (no threshold or no boundary) means ALWAYS: the system never assumes
     * an amount or a boundary the business has not given.
     */
    public static boolean requiresVerification(BigDecimal amount, BigDecimal threshold, ThresholdBoundary boundary) {
        if (threshold == null || boundary == null) {
            return true;
        }
        int c = amount.compareTo(threshold);
        return boundary == ThresholdBoundary.ABOVE ? c > 0 : c >= 0;
    }

    /** NOT_PAID, PARTIALLY_PAID or SETTLED: only VERIFIED money counts. */
    public static String settlement(BigDecimal requested, BigDecimal verified) {
        if (verified.signum() <= 0) {
            return "NOT_PAID";
        }
        return verified.compareTo(requested) >= 0 ? "SETTLED" : "PARTIALLY_PAID";
    }
}
