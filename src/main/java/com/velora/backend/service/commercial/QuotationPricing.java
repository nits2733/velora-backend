package com.velora.backend.service.commercial;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The commercial arithmetic, in one place and free of any framework so it can be tested exhaustively.
 * <pre>
 *   cost            = sum of the internal cost lines
 *   list price      = cost / (1 - margin%)          (margin is a gross margin on the SELLING price)
 *   discount amount = list price x discount%
 *   final amount    = list price - discount amount  (what the customer pays)
 *   effective margin= (final - cost) / final        (after the discount)
 * </pre>
 * Every money figure is rounded to 2 places, HALF_UP, once, at the step shown - never re-rounded downstream, so the
 * parts always add up to the total. Tax is deliberately absent: the tax treatment is not a confirmed business rule.
 */
public final class QuotationPricing {

    static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    static final int SCALE = 2;

    private QuotationPricing() {
    }

    public record Result(BigDecimal costTotal, BigDecimal listPrice, BigDecimal discountAmount, BigDecimal finalAmount,
                         BigDecimal effectiveMarginPercent) {
    }

    /**
     * @param marginPercent   0 &lt;= m &lt; 100, required whenever there is any cost
     * @param discountPercent 0 &lt;= d &lt;= 100, null means none
     * @throws IllegalArgumentException for a negative cost or a percentage outside its range
     */
    public static Result calculate(BigDecimal costTotal, BigDecimal marginPercent, BigDecimal discountPercent) {
        BigDecimal cost = money(costTotal == null ? BigDecimal.ZERO : costTotal);
        if (cost.signum() < 0) {
            throw new IllegalArgumentException("Cost cannot be negative");
        }
        BigDecimal discount = discountPercent == null ? BigDecimal.ZERO : discountPercent;
        if (discount.signum() < 0 || discount.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("Discount must be between 0 and 100 percent");
        }
        if (cost.signum() == 0) {
            return new Result(cost, money(BigDecimal.ZERO), money(BigDecimal.ZERO), money(BigDecimal.ZERO), null);
        }
        if (marginPercent == null) {
            throw new IllegalArgumentException("Enter the company margin");
        }
        if (marginPercent.signum() < 0 || marginPercent.compareTo(HUNDRED) >= 0) {
            throw new IllegalArgumentException("Margin must be at least 0 and below 100 percent");
        }
        BigDecimal keep = BigDecimal.ONE.subtract(marginPercent.divide(HUNDRED, 10, RoundingMode.HALF_UP));
        BigDecimal listPrice = money(cost.divide(keep, 10, RoundingMode.HALF_UP));
        BigDecimal discountAmount = money(listPrice.multiply(discount).divide(HUNDRED, 10, RoundingMode.HALF_UP));
        BigDecimal finalAmount = listPrice.subtract(discountAmount);
        BigDecimal effective = finalAmount.signum() == 0 ? null
                : finalAmount.subtract(cost).multiply(HUNDRED).divide(finalAmount, SCALE, RoundingMode.HALF_UP);
        return new Result(cost, listPrice, discountAmount, finalAmount, effective);
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(SCALE, RoundingMode.HALF_UP);
    }
}
