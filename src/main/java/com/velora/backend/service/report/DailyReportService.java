package com.velora.backend.service.report;

import com.velora.backend.dto.report.DailyReportListItem;
import com.velora.backend.dto.report.DailyReportResponse;
import com.velora.backend.dto.report.SaveDailyReportRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.report.DailyReport;
import com.velora.backend.entity.report.DailyReportAttendance;
import com.velora.backend.entity.report.DailyReportMedia;
import com.velora.backend.entity.report.MediaPhase;
import com.velora.backend.entity.report.ReportMediaType;
import com.velora.backend.entity.report.ReportStatus;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.entity.workforce.Worker;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.report.ReportMapper;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.repository.project.ProjectSupervisorRepository;
import com.velora.backend.repository.report.DailyReportRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.repository.workforce.WorkerRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.media.ImageUrlPolicy;
import com.velora.backend.service.notification.NotificationService;
import com.velora.backend.util.PageResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Internal daily reports. Any ACTIVELY assigned supervisor (primary or additional) may file and complete the day's report
 * for a live project; the actual person is recorded. Admin reviews: approve, or ask for a correction. An approved report is
 * locked. Customers never see a report; see {@link CustomerUpdateService}.
 */
@Service
@RequiredArgsConstructor
public class DailyReportService {

    static final ZoneId OPS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final int MAX_MEDIA = 30;

    private final DailyReportRepository reportRepository;
    private final ProjectRepository projectRepository;
    private final ProjectSupervisorRepository supervisorRepository;
    private final WorkerRepository workerRepository;
    private final UserRepository userRepository;
    private final ReportMapper mapper;
    private final ImageUrlPolicy imageUrlPolicy;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    // ------------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public PageResponse<DailyReportListItem> listForProject(UserPrincipal actor, Long projectId, Pageable pageable) {
        requireProjectRead(actor, projectId);
        return PageResponse.from(reportRepository.findByProjectId(projectId, page(pageable)).map(mapper::toListItem));
    }

    /** Cross-project queue for reviewers. */
    @Transactional(readOnly = true)
    public PageResponse<DailyReportListItem> queue(UserPrincipal actor, ReportStatus status, Pageable pageable) {
        requireReviewer(actor);
        return PageResponse.from((status == null ? reportRepository.findAll(page(pageable)) : reportRepository.findByStatus(status, page(pageable)))
                .map(mapper::toListItem));
    }

    @Transactional(readOnly = true)
    public DailyReportResponse get(UserPrincipal actor, Long reportId) {
        DailyReport r = load(reportId);
        requireProjectRead(actor, r.getProject().getId());
        return mapper.toResponse(r);
    }

    // ------------------------------------------------------------------ supervisor

    @Transactional
    public DailyReportResponse create(UserPrincipal actor, Long projectId, SaveDailyReportRequest request) {
        Project project = lockProject(projectId);
        requireAssignedSupervisor(actor, projectId);
        if (project.getStatus() != ProjectStatus.IN_PROGRESS) {
            throw new InvalidStateTransitionException("Daily reports are filed while the project is in progress");
        }
        if (request.reportDate().isAfter(LocalDate.now(OPS_ZONE))) {
            throw new IllegalArgumentException("A report cannot be dated in the future");
        }
        if (reportRepository.existsByProjectIdAndReportDate(projectId, request.reportDate())) {
            throw new DuplicateResourceException("A report for " + request.reportDate() + " already exists for this project. Open it and edit it");
        }
        User user = userRepository.getReferenceById(actor.getId());
        DailyReport report = DailyReport.builder().project(project).reportDate(request.reportDate()).submittedBy(user).lastEditedBy(user).build();
        apply(report, request, user);
        report = reportRepository.saveAndFlush(report);
        notifyReviewers(report, "Daily report submitted", actor);
        return mapper.toResponse(report);
    }

    @Transactional
    public DailyReportResponse update(UserPrincipal actor, Long reportId, SaveDailyReportRequest request) {
        DailyReport report = load(reportId);
        lockProject(report.getProject().getId());
        report = load(reportId);
        requireAssignedSupervisor(actor, report.getProject().getId());
        if (report.getStatus() == ReportStatus.APPROVED) {
            throw new InvalidStateTransitionException("An approved report is locked");
        }
        if (!report.getReportDate().equals(request.reportDate())) {
            throw new IllegalArgumentException("The report date cannot be changed");
        }
        User user = userRepository.getReferenceById(actor.getId());
        boolean resubmission = report.getStatus() == ReportStatus.CORRECTION_REQUESTED;
        apply(report, request, user);
        report.setLastEditedBy(user);
        report.setStatus(ReportStatus.SUBMITTED);
        report.setReviewedBy(null);
        report.setReviewedAt(null);
        report.setReviewNote(null);
        reportRepository.flush();
        if (resubmission) {
            notifyReviewers(report, "Daily report resubmitted", actor);
        }
        return mapper.toResponse(report);
    }

    // ------------------------------------------------------------------ review

    @Transactional
    public DailyReportResponse approve(UserPrincipal actor, Long reportId) {
        DailyReport report = reviewable(actor, reportId);
        review(report, actor, ReportStatus.APPROVED, null);
        auditLogService.record(AuditAction.DAILY_REPORT_REVIEWED, "DailyReport", report.getId(),
                "Approved the " + report.getReportDate() + " report of " + report.getProject().getProjectCode());
        return mapper.toResponse(report);
    }

    @Transactional
    public DailyReportResponse requestCorrection(UserPrincipal actor, Long reportId, String note) {
        DailyReport report = reviewable(actor, reportId);
        review(report, actor, ReportStatus.CORRECTION_REQUESTED, note.trim());
        auditLogService.record(AuditAction.DAILY_REPORT_REVIEWED, "DailyReport", report.getId(),
                "Asked for a correction to the " + report.getReportDate() + " report of " + report.getProject().getProjectCode());
        for (User u : new HashSet<>(List.of(report.getSubmittedBy(), report.getLastEditedBy()))) {
            notificationService.create(u, NotificationType.DAILY_REPORT_CORRECTION, "Correction requested on a daily report",
                    report.getProject().getProjectCode() + ", " + report.getReportDate() + ": " + note.trim(), report.getProject().getBooking().getId());
        }
        return mapper.toResponse(report);
    }

    private DailyReport reviewable(UserPrincipal actor, Long reportId) {
        requireReviewer(actor);
        DailyReport probe = load(reportId);
        lockProject(probe.getProject().getId());
        DailyReport report = load(reportId);
        if (report.getStatus() != ReportStatus.SUBMITTED) {
            throw new InvalidStateTransitionException("Only a submitted report can be reviewed (it is " + report.getStatus() + ")");
        }
        if (report.getSubmittedBy().getId().equals(actor.getId()) || report.getLastEditedBy().getId().equals(actor.getId())) {
            throw new UnauthorizedActionException("You cannot review a report you filed or edited yourself");
        }
        return report;
    }

    private void review(DailyReport report, UserPrincipal actor, ReportStatus status, String note) {
        report.setStatus(status);
        report.setReviewedBy(userRepository.getReferenceById(actor.getId()));
        report.setReviewedAt(java.time.Instant.now());
        report.setReviewNote(note);
        reportRepository.flush();
    }

    // ------------------------------------------------------------------ building the report

    private void apply(DailyReport r, SaveDailyReportRequest q, User actor) {
        r.setTodaysWork(q.todaysWork().trim());
        r.setCompletionPercent(q.completionPercent() == null ? null : q.completionPercent().shortValue());
        r.setCompletionNote(blank(q.completionNote()));
        r.setPendingWork(blank(q.pendingWork()));
        r.setMaterialRequirements(blank(q.materialRequirements()));
        r.setMaterialShortages(blank(q.materialShortages()));
        r.setIssues(blank(q.issues()));
        r.setNextDayPlan(blank(q.nextDayPlan()));
        r.setCleanlinessNote(blank(q.cleanlinessNote()));
        r.setSafetyNote(blank(q.safetyNote()));
        r.setMaterialQualityNote(blank(q.materialQualityNote()));
        applyAttendance(r, q.attendance() == null ? List.of() : q.attendance());
        applyMedia(r, q.media() == null ? List.of() : q.media(), actor);
    }

    private void applyAttendance(DailyReport r, List<SaveDailyReportRequest.Attendance> wanted) {
        Set<Long> seen = new HashSet<>();
        for (var a : wanted) {
            if (!seen.add(a.workerId())) {
                throw new IllegalArgumentException("A worker can appear only once in the attendance");
            }
        }
        Map<Long, DailyReportAttendance> existing = new HashMap<>();
        r.getAttendance().forEach(a -> existing.put(a.getWorker().getId(), a));
        r.getAttendance().removeIf(a -> !seen.contains(a.getWorker().getId()));
        for (var a : wanted) {
            DailyReportAttendance row = existing.get(a.workerId());
            if (row == null) {
                Worker w = workerRepository.findById(a.workerId()).orElseThrow(() -> new IllegalArgumentException("Unknown worker: " + a.workerId()));
                if (!w.isActive()) {
                    throw new IllegalArgumentException(w.getFullName() + " is no longer active");
                }
                row = DailyReportAttendance.builder().report(r).worker(w).build();
                r.getAttendance().add(row);
            }
            row.setStatus(a.status());
            row.setActivity(blank(a.activity()));
        }
    }

    private void applyMedia(DailyReport r, List<SaveDailyReportRequest.Media> wanted, User actor) {
        if (wanted.size() > MAX_MEDIA) {
            throw new IllegalArgumentException("A report can carry at most " + MAX_MEDIA + " photos");
        }
        Map<Long, DailyReportMedia> existing = new HashMap<>();
        r.getMedia().forEach(m -> existing.put(m.getId(), m));
        Set<Long> keep = new HashSet<>();
        List<DailyReportMedia> added = new ArrayList<>();
        for (var m : wanted) {
            if (m.type() == ReportMediaType.VIDEO) {
                // Video upload is not built (the media service only accepts images), so a video link cannot be verified as ours.
                throw new IllegalArgumentException("Video upload is not available yet. Attach photos for now");
            }
            MediaPhase phase = m.phase() == null ? MediaPhase.PROGRESS : m.phase();
            if (m.id() != null) {
                DailyReportMedia row = existing.get(m.id());
                if (row == null) {
                    throw new IllegalArgumentException("Unknown photo on this report: " + m.id());
                }
                row.setPhase(phase);
                row.setCaption(blank(m.caption()));
                keep.add(m.id());
            } else {
                imageUrlPolicy.requireOwnImage(m.url(), "url");
                added.add(DailyReportMedia.builder().report(r).mediaType(ReportMediaType.PHOTO).phase(phase).url(m.url().trim())
                        .caption(blank(m.caption())).uploadedBy(actor).build());
            }
        }
        r.getMedia().removeIf(m -> m.getId() != null && !keep.contains(m.getId()));
        r.getMedia().addAll(added);
    }

    // ------------------------------------------------------------------ access and helpers

    private Project lockProject(Long projectId) {
        projectRepository.findWithLockById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        return projectRepository.findById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
    }

    private DailyReport load(Long id) {
        DailyReport r = reportRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Daily report not found"));
        Hibernate.initialize(r.getAttendance());
        Hibernate.initialize(r.getMedia());
        return r;
    }

    private void requireAssignedSupervisor(UserPrincipal actor, Long projectId) {
        if (!(actor.isInternal() && actor.hasPermission(Permission.SUPERVISE_PROJECTS)
                && supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(projectId, actor.getId()))) {
            throw new UnauthorizedActionException("Only a supervisor assigned to this project can file its daily report");
        }
    }

    private void requireProjectRead(UserPrincipal actor, Long projectId) {
        if (isReviewer(actor) || (actor.isInternal() && (actor.hasPermission(Permission.CREATE_PROJECTS) || actor.hasPermission(Permission.VIEW_ALL_PROJECTS)))) {
            if (!projectRepository.existsById(projectId)) {
                throw new ResourceNotFoundException("Project not found");
            }
            return;
        }
        if (actor.isInternal() && actor.hasPermission(Permission.SUPERVISE_PROJECTS)
                && supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(projectId, actor.getId())) {
            return;
        }
        throw new UnauthorizedActionException("You are not assigned to this project");
    }

    static boolean isReviewer(UserPrincipal a) {
        return a.isInternal() && a.hasPermission(Permission.REVIEW_DAILY_REPORTS);
    }

    private static void requireReviewer(UserPrincipal a) {
        if (!isReviewer(a)) {
            throw new UnauthorizedActionException("You may not review daily reports");
        }
    }

    private static Pageable page(Pageable p) {
        return PageRequest.of(p.getPageNumber(), p.getPageSize(), Sort.by(Sort.Direction.DESC, "reportDate").and(Sort.by(Sort.Direction.DESC, "id")));
    }

    private void notifyReviewers(DailyReport report, String title, UserPrincipal actor) {
        List<User> recipients = new ArrayList<>(userRepository.findByRole(Role.ADMIN));
        for (User staff : userRepository.findByRole(Role.STAFF)) {
            Hibernate.initialize(staff.getPermissions());
            if (staff.getAccountStatus() != AccountStatus.SUSPENDED && isReviewer(UserPrincipal.fromEntity(staff))) {
                recipients.add(staff);
            }
        }
        String body = report.getProject().getProjectCode() + ", " + report.getReportDate() + ", filed by " + report.getLastEditedBy().getFullName() + ".";
        for (User u : recipients) {
            if (!Objects.equals(u.getId(), actor.getId())) {
                notificationService.create(u, NotificationType.DAILY_REPORT_SUBMITTED, title, body, report.getProject().getBooking().getId());
            }
        }
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
