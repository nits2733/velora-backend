package com.velora.backend.dto.report;

import com.velora.backend.entity.report.MediaPhase;
import com.velora.backend.entity.report.UpdateStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Staff view of a customer update (draft or published). */
public record CustomerUpdateResponse(Long id, Long projectId, Long reportId, LocalDate reportDate, String summary, String progressLabel,
                                     UpdateStatus status, List<Photo> photos, String createdByName, String publishedByName, Instant publishedAt) {
    public record Photo(Long mediaId, String url, MediaPhase phase) {
    }
}
