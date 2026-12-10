package com.velora.backend.dto.offer;

import jakarta.validation.constraints.NotNull;

public record OfferActiveRequest(@NotNull Boolean active) {
}
