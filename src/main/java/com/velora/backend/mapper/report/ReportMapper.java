package com.velora.backend.mapper.report;

import com.velora.backend.dto.report.CustomerProgressUpdateResponse;
import com.velora.backend.dto.report.CustomerUpdateResponse;
import com.velora.backend.dto.report.DailyReportListItem;
import com.velora.backend.dto.report.DailyReportResponse;
import com.velora.backend.dto.report.WorkerResponse;
import com.velora.backend.entity.report.CustomerUpdate;
import com.velora.backend.entity.report.DailyReport;
import com.velora.backend.entity.workforce.Worker;
import org.springframework.stereotype.Component;

@Component
public class ReportMapper {

    public WorkerResponse toResponse(Worker w) {
        return new WorkerResponse(w.getId(), w.getFullName(), w.getWorkerType(), w.getTrade(), w.isActive());
    }

    public DailyReportListItem toListItem(DailyReport r) {
        return new DailyReportListItem(r.getId(), r.getProject().getId(), r.getProject().getProjectCode(),
                r.getProject().getBooking().getCustomer().getFullName(), r.getProject().getBooking().getLocation(), r.getReportDate(), r.getStatus(),
                r.getSubmittedBy().getFullName(), r.getCompletionPercent() == null ? null : r.getCompletionPercent().intValue(),
                (int) r.getMedia().stream().filter(m -> m.getMediaType() == com.velora.backend.entity.report.ReportMediaType.PHOTO).count(), r.getUpdatedAt());
    }

    public DailyReportResponse toResponse(DailyReport r) {
        return new DailyReportResponse(r.getId(), r.getProject().getId(), r.getProject().getProjectCode(),
                r.getProject().getBooking().getCustomer().getFullName(), r.getProject().getBooking().getLocation(),
                r.getReportDate(), r.getStatus(), r.getSubmittedBy().getFullName(), r.getSubmittedAt(), r.getLastEditedBy().getFullName(), r.getUpdatedAt(),
                r.getTodaysWork(), r.getCompletionPercent() == null ? null : r.getCompletionPercent().intValue(), r.getCompletionNote(), r.getPendingWork(),
                r.getMaterialRequirements(), r.getMaterialShortages(), r.getIssues(), r.getNextDayPlan(), r.getCleanlinessNote(), r.getSafetyNote(),
                r.getMaterialQualityNote(),
                r.getAttendance().stream().map(a -> new DailyReportResponse.Attendance(a.getWorker().getId(), a.getWorker().getFullName(),
                        a.getWorker().getTrade(), a.getWorker().getWorkerType().name(), a.getStatus(), a.getActivity())).toList(),
                r.getMedia().stream().map(m -> new DailyReportResponse.Media(m.getId(), m.getMediaType(), m.getPhase(), m.getUrl(), m.getCaption())).toList(),
                r.getReviewedBy() == null ? null : r.getReviewedBy().getFullName(), r.getReviewedAt(), r.getReviewNote());
    }

    public CustomerUpdateResponse toResponse(CustomerUpdate u) {
        return new CustomerUpdateResponse(u.getId(), u.getProject().getId(), u.getReport().getId(), u.getReport().getReportDate(), u.getSummary(),
                u.getProgressLabel(), u.getStatus(),
                u.getPhotos().stream().map(m -> new CustomerUpdateResponse.Photo(m.getId(), m.getUrl(), m.getPhase())).toList(),
                u.getCreatedBy().getFullName(), u.getPublishedBy() == null ? null : u.getPublishedBy().getFullName(), u.getPublishedAt());
    }

    /** The only shape a customer receives. */
    public CustomerProgressUpdateResponse toCustomer(CustomerUpdate u) {
        return new CustomerProgressUpdateResponse(u.getId(), u.getReport().getReportDate(), u.getSummary(), u.getProgressLabel(), u.getPublishedAt(),
                u.getPhotos().stream().map(m -> new CustomerProgressUpdateResponse.Photo(m.getUrl(), m.getPhase())).toList());
    }
}
