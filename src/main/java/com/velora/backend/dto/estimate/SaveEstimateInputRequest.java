package com.velora.backend.dto.estimate;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SaveEstimateInputRequest(
        Long siteVisitId,
        @Size(max = 10000) String technicalNotes,
        @NotNull @Size(max = 100) List<@Valid EstimateItemRequest> items
) {
}
