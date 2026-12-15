package com.velora.backend.dto;

import com.velora.backend.dto.quotation.QuotationLineItemRequest;
import com.velora.backend.dto.quotation.SaveQuotationRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Money and quantity fields are bounded to their database columns; a hostile exponent is refused cheaply. */
class MoneyFieldValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static QuotationLineItemRequest line(String qty, String unitPrice, String amount) {
        return new QuotationLineItemRequest("x", qty == null ? null : new BigDecimal(qty), null,
                unitPrice == null ? null : new BigDecimal(unitPrice), new BigDecimal(amount));
    }

    @Test
    void aHugeExponentAmountIsRejectedImmediately() {
        long start = System.nanoTime();
        var violations = validator.validate(line(null, null, "1e50000000"));
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertThat(violations).isNotEmpty();
        assertThat(millis).as("validation must not do arithmetic on the exponent").isLessThan(1000);
    }

    @Test
    void amountsBeyondTheColumnOrWithMoreThanTwoDecimalsAreRejected() {
        assertThat(validator.validate(line(null, null, "12345678901.00"))).isNotEmpty();
        assertThat(validator.validate(line(null, null, "10.001"))).isNotEmpty();
        assertThat(validator.validate(line("123456789.00", null, "1.00"))).isNotEmpty();
        assertThat(validator.validate(line(null, null, "9999999999.99"))).isEmpty();
        assertThat(validator.validate(line("500", "20.00", "10000.00"))).isEmpty();
    }

    @Test
    void aQuotationMayHoldAtMostFiftyLines() {
        List<QuotationLineItemRequest> many = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            many.add(line(null, null, "1.00"));
        }
        assertThat(validator.validate(new SaveQuotationRequest(null, many, null))).isNotEmpty();
        assertThat(validator.validate(new SaveQuotationRequest(null, many.subList(0, 50), null))).isEmpty();
    }
}
