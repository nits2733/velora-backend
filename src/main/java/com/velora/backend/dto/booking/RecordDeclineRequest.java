package com.velora.backend.dto.booking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Why the assigned professional turned the job down, as told to the admin. */
public record RecordDeclineRequest(@NotBlank @Size(max = 500) String reason) {
}
