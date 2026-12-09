package com.velora.backend.dto.user;

import jakarta.validation.constraints.Size;

/** An empty or missing note clears the existing one. */
public record CustomerNoteRequest(
        @Size(max = 2000) String note
) {
}
