package com.velora.backend.dto.sitevisit;

import com.velora.backend.entity.sitevisit.MeasurementUnit;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** One measured area. At least one of length, width and height is required (checked in the service). */
public record MeasurementRequest(
        @NotBlank @Size(max = 120) String areaLabel,
        @DecimalMin("0.01") @DecimalMax("99999999.99") BigDecimal length,
        @DecimalMin("0.01") @DecimalMax("99999999.99") BigDecimal width,
        @DecimalMin("0.01") @DecimalMax("99999999.99") BigDecimal height,
        @NotNull MeasurementUnit unit,
        @Size(max = 500) String notes
) {
}
