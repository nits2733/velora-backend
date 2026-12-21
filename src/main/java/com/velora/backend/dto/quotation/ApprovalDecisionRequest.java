package com.velora.backend.dto.quotation;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ApprovalDecisionRequest(@NotNull Boolean approve, @Size(max = 1000) String comment) {
}
