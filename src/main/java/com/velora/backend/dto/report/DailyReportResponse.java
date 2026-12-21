package com.velora.backend.dto.report;

import com.velora.backend.entity.report.AttendanceStatus;
import com.velora.backend.entity.report.MediaPhase;
import com.velora.backend.entity.report.ReportMediaType;
import com.velora.backend.entity.report.ReportStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** INTERNAL. Never shown to customers. */
public record DailyReportResponse(
        Long id, Long projectId, String projectCode, String customerName, String location,
        LocalDate reportDate, ReportStatus status, String submittedByName, Instant submittedAt, String lastEditedByName, Instant updatedAt,
        String todaysWork, Integer completionPercent, String completionNote, String pendingWork, String materialRequirements,
        String materialShortages, String issues, String nextDayPlan, String cleanlinessNote, String safetyNote, String materialQualityNote,
        List<Attendance> attendance, List<Media> media,
        String reviewedByName, Instant reviewedAt, String reviewNote
) {
    public record Attendance(Long workerId, String workerName, String trade, String workerType, AttendanceStatus status, String activity) {
    }

    public record Media(Long id, ReportMediaType type, MediaPhase phase, String url, String caption) {
    }
}
