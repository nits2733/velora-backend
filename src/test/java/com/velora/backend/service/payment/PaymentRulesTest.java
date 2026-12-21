package com.velora.backend.service.payment;

import com.velora.backend.entity.payment.ThresholdBoundary;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentRulesTest {

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    @Test
    void money_normalisesToTwoDecimals() {
        assertThat(PaymentRules.money(d("100"), "Amount")).isEqualByComparingTo("100.00").extracting(BigDecimal::scale).isEqualTo(2);
    }

    @Test
    void money_rejectsZeroNegativeNullAndTooManyDecimals() {
        assertThatThrownBy(() -> PaymentRules.money(null, "Amount")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentRules.money(d("0"), "Amount")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentRules.money(d("-5"), "Amount")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentRules.money(d("10.001"), "Amount")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentRules.money(d("1000000000000"), "Amount")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unconfiguredThreshold_alwaysNeedsDirector() {
        assertThat(PaymentRules.requiresVerification(d("1.00"), null, null)).isTrue();
        assertThat(PaymentRules.requiresVerification(d("1.00"), d("5000"), null)).isTrue();
        assertThat(PaymentRules.requiresVerification(d("1.00"), null, ThresholdBoundary.ABOVE)).isTrue();
    }

    @Test
    void exactBoundary_followsTheChosenBoundary() {
        assertThat(PaymentRules.requiresVerification(d("5000.00"), d("5000.00"), ThresholdBoundary.ABOVE)).isFalse();
        assertThat(PaymentRules.requiresVerification(d("5000.01"), d("5000.00"), ThresholdBoundary.ABOVE)).isTrue();
        assertThat(PaymentRules.requiresVerification(d("5000.00"), d("5000.00"), ThresholdBoundary.AT_OR_ABOVE)).isTrue();
        assertThat(PaymentRules.requiresVerification(d("4999.99"), d("5000.00"), ThresholdBoundary.AT_OR_ABOVE)).isFalse();
    }

    @Test
    void settlement_countsOnlyVerifiedMoney() {
        assertThat(PaymentRules.settlement(d("100"), d("0"))).isEqualTo("NOT_PAID");
        assertThat(PaymentRules.settlement(d("100"), d("40"))).isEqualTo("PARTIALLY_PAID");
        assertThat(PaymentRules.settlement(d("100"), d("100"))).isEqualTo("SETTLED");
    }
}
