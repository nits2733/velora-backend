package com.velora.backend.dto.quotation;

import com.velora.backend.entity.quotation.CostCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** INTERNAL cost line. */
public record CostLineRequest(
        @NotNull CostCategory category,
        @NotBlank @Size(max = 300) String description,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal quantity,
        @Size(max = 30) String unit,
        @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal unitCost,
        @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal amount,
        Long sourceEstimateItemId
) {
}
