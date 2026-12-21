package com.velora.backend.dto.report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** {@code reportId} is required when creating and ignored when editing. */
public record SaveCustomerUpdateRequest(Long reportId, @NotBlank @Size(max = 2000) String summary, @Size(max = 60) String progressLabel,
                                        @Size(max = 12) List<Long> photoIds) {
}
