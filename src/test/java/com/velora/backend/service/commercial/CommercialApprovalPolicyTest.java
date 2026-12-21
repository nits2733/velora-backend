package com.velora.backend.service.commercial;

import com.velora.backend.entity.commercial.CommercialSettings;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CommercialApprovalPolicyTest {

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    private static CommercialSettings settings(String maxDiscount, String minMargin, String terms) {
        CommercialSettings s = new CommercialSettings();
        s.setMaxDiscountPercent(maxDiscount == null ? null : d(maxDiscount));
        s.setMinMarginPercent(minMargin == null ? null : d(minMargin));
        s.setStandardPaymentTerms(terms);
        return s;
    }

    private static List<String> reasons(String cost, String margin, String discount, String terms, String special,
                                        CommercialSettings s) {
        var pricing = QuotationPricing.calculate(d(cost), d(margin), discount == null ? null : d(discount));
        return CommercialApprovalPolicy.reasonsForApproval(pricing, discount == null ? null : d(discount), terms, special, s);
    }

    @Test
    void withinConfiguredLimitsNeedsNoApproval() {
        assertThat(reasons("80000", "20", "2", null, null, settings("5", "15", "50-50"))).isEmpty();
    }

    @Test
    void unconfiguredLimitsFailClosed() {
        List<String> r = reasons("80000", "20", "2", null, null, settings(null, null, null));
        assertThat(r).hasSize(2);
    }

    @Test
    void noDiscountAndNoMinMarginStillRequiresApprovalBecauseMarginCannotBeVerified() {
        assertThat(reasons("80000", "20", null, null, null, settings(null, null, null))).hasSize(1);
    }

    @Test
    void discountAboveMaxTriggers() {
        assertThat(reasons("80000", "30", "10", null, null, settings("5", "15", null)))
                .anyMatch(x -> x.contains("above"));
    }

    @Test
    void marginBelowMinTriggers() {
        assertThat(reasons("80000", "10", null, null, null, settings("5", "15", null)))
                .anyMatch(x -> x.contains("below"));
    }

    @Test
    void discountPushingEffectiveMarginBelowMinTriggers() {
        assertThat(reasons("80000", "20", "5", null, null, settings("5", "18", null)))
                .anyMatch(x -> x.contains("below"));
    }

    @Test
    void specialTermsTrigger() {
        assertThat(reasons("80000", "20", null, null, "30 days credit", settings("5", "15", null))).hasSize(1);
    }

    @Test
    void paymentTermsDifferingFromStandardTrigger() {
        assertThat(reasons("80000", "20", null, "100% after handover", null, settings("5", "15", "50% advance"))).hasSize(1);
        assertThat(reasons("80000", "20", null, "50% advance", null, settings("5", "15", "50% advance"))).isEmpty();
    }

    @Test
    void aHugeTotalAloneIsNotATrigger() {
        assertThat(reasons("900000000", "25", null, null, null, settings("5", "15", null))).isEmpty();
    }
}
