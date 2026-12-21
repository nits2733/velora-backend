package com.velora.backend.dto.project;

import com.velora.backend.entity.project.MediaPhase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Admin-authored progress update. {@code updateDate} defaults to today; photos are images uploaded through the app. */
public record SaveCustomerUpdateRequest(LocalDate updateDate, @NotBlank @Size(max = 2000) String summary, @Size(max = 60) String progressLabel,
                                        @Valid @Size(max = 12) List<Photo> photos) {
    public record Photo(@NotBlank @Size(max = 1000) String url, @NotNull MediaPhase phase) {
    }
}
