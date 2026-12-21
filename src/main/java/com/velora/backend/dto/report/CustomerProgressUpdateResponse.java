package com.velora.backend.dto.report;

import com.velora.backend.entity.report.MediaPhase;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** What a customer sees. Deliberately has no worker, attendance, shortage, issue or staff-identity field. */
public record CustomerProgressUpdateResponse(Long id, LocalDate date, String summary, String progressLabel, Instant publishedAt, List<Photo> photos) {
    public record Photo(String url, MediaPhase phase) {
    }
}
