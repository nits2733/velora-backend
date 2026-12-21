package com.velora.backend.dto.project;

import com.velora.backend.entity.project.MediaPhase;
import com.velora.backend.entity.project.UpdateStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Staff view of a customer update (draft or published). */
public record CustomerUpdateResponse(Long id, Long projectId, LocalDate updateDate, String summary, String progressLabel, UpdateStatus status,
                                     List<Photo> photos, String createdByName, String publishedByName, Instant publishedAt) {
    public record Photo(String url, MediaPhase phase) {
    }
}
