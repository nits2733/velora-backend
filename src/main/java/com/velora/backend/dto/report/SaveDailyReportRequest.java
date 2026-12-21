package com.velora.backend.dto.report;

import com.velora.backend.entity.report.AttendanceStatus;
import com.velora.backend.entity.report.MediaPhase;
import com.velora.backend.entity.report.ReportMediaType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** Full replacement of the report body. Attendance and media lists are the complete desired state. */
public record SaveDailyReportRequest(
        @NotNull LocalDate reportDate,
        @NotBlank @Size(max = 5000) String todaysWork,
        @Min(0) @Max(100) Integer completionPercent,
        @Size(max = 500) String completionNote,
        @Size(max = 5000) String pendingWork,
        @Size(max = 5000) String materialRequirements,
        @Size(max = 5000) String materialShortages,
        @Size(max = 5000) String issues,
        @Size(max = 5000) String nextDayPlan,
        @Size(max = 1000) String cleanlinessNote,
        @Size(max = 1000) String safetyNote,
        @Size(max = 1000) String materialQualityNote,
        @Valid @Size(max = 200) List<Attendance> attendance,
        @Valid @Size(max = 30) List<Media> media
) {
    public record Attendance(@NotNull Long workerId, @NotNull AttendanceStatus status, @Size(max = 500) String activity) {
    }

    /** {@code id} is set to keep a photo that is already on the report. */
    public record Media(Long id, @NotNull ReportMediaType type, MediaPhase phase, @NotBlank @Size(max = 1000) String url, @Size(max = 300) String caption) {
    }
}
