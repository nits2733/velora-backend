package com.velora.backend.dto.report;

import com.velora.backend.entity.report.ReportStatus;
import java.time.Instant;
import java.time.LocalDate;

public record DailyReportListItem(Long id, Long projectId, String projectCode, String customerName, String location, LocalDate reportDate,
                                  ReportStatus status, String submittedByName, Integer completionPercent, int photoCount, Instant updatedAt) {
}
