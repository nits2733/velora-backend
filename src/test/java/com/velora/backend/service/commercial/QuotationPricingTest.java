package com.velora.backend.service.commercial;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuotationPricingTest {

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void listPriceIsCostOverOneMinusMargin() {
        var r = QuotationPricing.calculate(d("80000"), d("20"), null);
        assertThat(r.listPrice()).isEqualByComparingTo("100000.00");
        assertThat(r.discountAmount()).isEqualByComparingTo("0.00");
        assertThat(r.finalAmount()).isEqualByComparingTo("100000.00");
        assertThat(r.effectiveMarginPercent()).isEqualByComparingTo("20.00");
    }

    @Test
    void discountReducesFinalAmountAndEffectiveMargin() {
        var r = QuotationPricing.calculate(d("80000"), d("20"), d("5"));
        assertThat(r.discountAmount()).isEqualByComparingTo("5000.00");
        assertThat(r.finalAmount()).isEqualByComparingTo("95000.00");
        assertThat(r.effectiveMarginPercent()).isEqualByComparingTo("15.79");
    }

    @Test
    void partsAlwaysAddUp() {
        var r = QuotationPricing.calculate(d("1234.57"), d("17.5"), d("3.3"));
        assertThat(r.listPrice().subtract(r.discountAmount())).isEqualByComparingTo(r.finalAmount());
        assertThat(r.finalAmount().scale()).isEqualTo(2);
    }

    @Test
    void zeroCostGivesZeroEverything() {
        var r = QuotationPricing.calculate(BigDecimal.ZERO, null, null);
        assertThat(r.finalAmount()).isEqualByComparingTo("0");
        assertThat(r.effectiveMarginPercent()).isNull();
    }

    @Test
    void hundredPercentDiscountGivesZeroFinalAndNoMargin() {
        var r = QuotationPricing.calculate(d("100"), d("10"), d("100"));
        assertThat(r.finalAmount()).isEqualByComparingTo("0");
        assertThat(r.effectiveMarginPercent()).isNull();
    }

    @Test
    void invalidInputsAreRejected() {
        assertThatThrownBy(() -> QuotationPricing.calculate(d("-1"), d("10"), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QuotationPricing.calculate(d("10"), d("100"), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QuotationPricing.calculate(d("10"), d("-1"), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QuotationPricing.calculate(d("10"), d("10"), d("100.01"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QuotationPricing.calculate(d("10"), d("10"), d("-0.1"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QuotationPricing.calculate(d("10"), null, null)).isInstanceOf(IllegalArgumentException.class);
    }
}
