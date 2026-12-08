package com.velora.backend.dto.booking;

import com.velora.backend.entity.booking.RequestType;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The request the customer app sends for every service: a long structured brief, a few images and an optional urgent flag. */
class BookingRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void start() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void stop() {
        factory.close();
    }

    private BookingRequest withNotes(String notes) {
        return new BookingRequest(RequestType.INDIVIDUAL_SERVICE, Instant.now().plus(1, ChronoUnit.DAYS), notes, 8L,
                null, null, null, null, "Madhapur, Hyderabad", List.of("https://img.example/1.jpg"), null);
    }

    @Test
    void acceptsAProjectBriefOfUpToFourThousandCharacters() {
        assertThat(validator.validate(withNotes("x".repeat(4000)))).isEmpty();
    }

    @Test
    void rejectsNotesOverFourThousandCharacters() {
        assertThat(validator.validate(withNotes("x".repeat(4001)))).hasSize(1);
    }

    @Test
    void urgentIsOptional() {
        BookingRequest request = new BookingRequest(RequestType.INDIVIDUAL_SERVICE, Instant.now().plus(1, ChronoUnit.DAYS),
                "leaking pipe", 9L, null, null, null, null, "Madhapur", null, true);
        assertThat(validator.validate(request)).isEmpty();
        assertThat(validator.validate(withNotes("ok"))).isEmpty();
    }

    @Test
    void stillRequiresAFutureVisitTime() {
        BookingRequest past = new BookingRequest(RequestType.INDIVIDUAL_SERVICE, Instant.now().minus(1, ChronoUnit.DAYS),
                "x", 8L, null, null, null, null, null, null, null);
        assertThat(validator.validate(past)).hasSize(1);
    }
}
