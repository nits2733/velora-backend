package com.velora.backend.dto.portfolio;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * A numbered pin on a design's cover photo ({@code images[0]}). {@code x} / {@code y} are fractions 0..1 of the
 * cover's width (from the left) and height (from the top); the position in the list is the pin number.
 */
public record DesignHotspot(
        @NotNull @DecimalMin("0") @DecimalMax("1") BigDecimal x,
        @NotNull @DecimalMin("0") @DecimalMax("1") BigDecimal y,
        @NotBlank @Size(max = 60) String title,
        @Size(max = 240) String body
) {
}
