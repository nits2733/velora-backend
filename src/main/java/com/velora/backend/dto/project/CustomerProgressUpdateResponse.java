package com.velora.backend.dto.project;

import com.velora.backend.entity.project.MediaPhase;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** What a customer sees: only the summary, label and chosen photographs. No staff identity or internal field. */
public record CustomerProgressUpdateResponse(Long id, LocalDate date, String summary, String progressLabel, Instant publishedAt, List<Photo> photos) {
    public record Photo(String url, MediaPhase phase) {
    }
}
