package com.velora.backend.service.report;

import com.velora.backend.dto.report.DailyReportResponse;
import com.velora.backend.dto.report.SaveDailyReportRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.report.AttendanceStatus;
import com.velora.backend.entity.report.DailyReport;
import com.velora.backend.entity.report.ReportMediaType;
import com.velora.backend.entity.report.ReportStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.entity.workforce.Worker;
import com.velora.backend.entity.workforce.WorkerType;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DailyReportServiceTest {

    @Mock DailyReportRepository reportRepository;
    @Mock ProjectRepository projectRepository;
    @Mock ProjectSupervisorRepository supervisorRepository;
    @Mock WorkerRepository workerRepository;
    @Mock UserRepository userRepository;
    @Mock ImageUrlPolicy imageUrlPolicy;
    @Mock NotificationService notificationService;
    @Mock AuditLogService auditLogService;

    private DailyReportService service;
    private Project project;
    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    private static UserPrincipal staff(long id, Permission... p) {
        return new UserPrincipal(id, "s" + id + "@t.test", "h", Role.STAFF, false, null, Set.of(p));
    }

    private final UserPrincipal primary = staff(3, Permission.SUPERVISE_PROJECTS);
    private final UserPrincipal additional = staff(4, Permission.SUPERVISE_PROJECTS);
    private final UserPrincipal stranger = staff(5, Permission.SUPERVISE_PROJECTS);
    private final UserPrincipal reviewer = staff(6, Permission.REVIEW_DAILY_REPORTS);
    private final UserPrincipal plain = staff(7, Permission.MANAGE_CUSTOMERS);

    private static SaveDailyReportRequest body(LocalDate date, List<SaveDailyReportRequest.Attendance> att, List<SaveDailyReportRequest.Media> media) {
        return new SaveDailyReportRequest(date, "Tiling in kitchen", 40, null, "Skirting", "Grout", "Tiles short by 3 boxes", "Delivery late", "Finish grout",
                "Clean", "Helmets worn", "Good", att, media);
    }

    @BeforeEach
    void setUp() {
        service = new DailyReportService(reportRepository, projectRepository, supervisorRepository, workerRepository, userRepository,
                new ReportMapper(), imageUrlPolicy, notificationService, auditLogService);
        User customer = User.builder().id(100L).fullName("Cust").role(Role.CUSTOMER).build();
        Booking booking = Booking.builder().id(5L).customer(customer).location("Pune").build();
        project = Project.builder().id(9L).projectCode("GV-2026-001").booking(booking).status(ProjectStatus.IN_PROGRESS).build();
        lenient().when(projectRepository.findById(9L)).thenReturn(Optional.of(project));
        lenient().when(projectRepository.findWithLockById(9L)).thenReturn(Optional.of(project));
        lenient().when(projectRepository.existsById(9L)).thenReturn(true);
        lenient().when(userRepository.getReferenceById(any())).thenAnswer(i -> User.builder().id(i.getArgument(0)).fullName("U" + i.getArgument(0)).build());
        lenient().when(userRepository.findByRole(any())).thenReturn(List.of());
        lenient().when(supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(9L, 3L)).thenReturn(true);
        lenient().when(supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(9L, 4L)).thenReturn(true);
        lenient().when(reportRepository.saveAndFlush(any(DailyReport.class))).thenAnswer(i -> { DailyReport r = i.getArgument(0); r.setId(50L); return r; });
    }

    private DailyReport stored(ReportStatus status, long submitter) {
        User u = User.builder().id(submitter).fullName("U" + submitter).build();
        DailyReport r = DailyReport.builder().id(50L).project(project).reportDate(today).status(status).todaysWork("x").submittedBy(u).lastEditedBy(u).build();
        if (status != ReportStatus.SUBMITTED) {
            r.setReviewedBy(User.builder().id(6L).fullName("R").build());
            r.setReviewedAt(java.time.Instant.now());
        }
        lenient().when(reportRepository.findById(50L)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void assignedSupervisorFilesAndTheActualPersonIsRecorded() {
        DailyReportResponse r = service.create(additional, 9L, body(today, List.of(), List.of()));
        assertThat(r.submittedByName()).isEqualTo("U4");
        assertThat(r.status()).isEqualTo(ReportStatus.SUBMITTED);
    }

    @Test
    void unassignedSupervisorAndNonSupervisorsCannotFile() {
        assertThatThrownBy(() -> service.create(stranger, 9L, body(today, List.of(), List.of()))).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.create(plain, 9L, body(today, List.of(), List.of()))).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.create(reviewer, 9L, body(today, List.of(), List.of()))).isInstanceOf(UnauthorizedActionException.class);
        verify(reportRepository, never()).saveAndFlush(any());
    }

    @Test
    void onlyInProgressProjectsTakeReports() {
        project.setStatus(ProjectStatus.SETUP);
        assertThatThrownBy(() -> service.create(primary, 9L, body(today, List.of(), List.of()))).isInstanceOf(InvalidStateTransitionException.class);
        project.setStatus(ProjectStatus.ON_HOLD);
        assertThatThrownBy(() -> service.create(primary, 9L, body(today, List.of(), List.of()))).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void futureDateAndDuplicateDayAreRefused() {
        assertThatThrownBy(() -> service.create(primary, 9L, body(today.plusDays(1), List.of(), List.of()))).isInstanceOf(IllegalArgumentException.class);
        when(reportRepository.existsByProjectIdAndReportDate(9L, today)).thenReturn(true);
        assertThatThrownBy(() -> service.create(primary, 9L, body(today, List.of(), List.of()))).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void videosAreRefusedUntilVideoUploadIsVerifiable() {
        var video = new SaveDailyReportRequest.Media(null, ReportMediaType.VIDEO, null, "https://x/v.mp4", null);
        assertThatThrownBy(() -> service.create(primary, 9L, body(today, List.of(), List.of(video)))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Video");
    }

    @Test
    void photosMustBeOurOwnUploads() {
        var photo = new SaveDailyReportRequest.Media(null, ReportMediaType.PHOTO, null, "https://evil.example/a.jpg", null);
        org.mockito.Mockito.doThrow(new IllegalArgumentException("not ours")).when(imageUrlPolicy).requireOwnImage(eq("https://evil.example/a.jpg"), any());
        assertThatThrownBy(() -> service.create(primary, 9L, body(today, List.of(), List.of(photo)))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void attendanceRejectsDuplicatesUnknownAndInactiveWorkers() {
        var a = new SaveDailyReportRequest.Attendance(1L, AttendanceStatus.PRESENT, "tiling");
        assertThatThrownBy(() -> service.create(primary, 9L, body(today, List.of(a, a), List.of()))).hasMessageContaining("only once");
        when(workerRepository.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(primary, 9L, body(today, List.of(a), List.of()))).hasMessageContaining("Unknown worker");
        Worker w = Worker.builder().id(1L).fullName("Raju").trade("Tiler").workerType(WorkerType.CONTRACTOR).active(false).build();
        when(workerRepository.findById(1L)).thenReturn(Optional.of(w));
        assertThatThrownBy(() -> service.create(primary, 9L, body(today, List.of(a), List.of()))).hasMessageContaining("no longer active");
    }

    @Test
    void attendanceIsRecordedAgainstExistingWorkerRecords() {
        Worker w = Worker.builder().id(1L).fullName("Raju").trade("Tiler").workerType(WorkerType.CONTRACTOR).active(true).build();
        when(workerRepository.findById(1L)).thenReturn(Optional.of(w));
        DailyReportResponse r = service.create(primary, 9L, body(today, List.of(new SaveDailyReportRequest.Attendance(1L, AttendanceStatus.HALF_DAY, "grouting")), List.of()));
        assertThat(r.attendance()).hasSize(1);
        assertThat(r.attendance().get(0).workerName()).isEqualTo("Raju");
        assertThat(r.attendance().get(0).status()).isEqualTo(AttendanceStatus.HALF_DAY);
    }

    @Test
    void approvedReportIsLockedAndDateCannotChange() {
        stored(ReportStatus.APPROVED, 3);
        assertThatThrownBy(() -> service.update(primary, 50L, body(today, List.of(), List.of()))).isInstanceOf(InvalidStateTransitionException.class);
        stored(ReportStatus.SUBMITTED, 3);
        assertThatThrownBy(() -> service.update(primary, 50L, body(today.minusDays(1), List.of(), List.of()))).hasMessageContaining("date");
    }

    @Test
    void reviewNeedsPermissionAndCannotBeDoneOnOwnReport() {
        stored(ReportStatus.SUBMITTED, 3);
        assertThatThrownBy(() -> service.approve(primary, 50L)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.approve(plain, 50L)).isInstanceOf(UnauthorizedActionException.class);
        stored(ReportStatus.SUBMITTED, 6);
        assertThatThrownBy(() -> service.approve(reviewer, 50L)).hasMessageContaining("yourself");
    }

    @Test
    void approveRecordsReviewerAndIsNotRepeatable() {
        DailyReport r = stored(ReportStatus.SUBMITTED, 3);
        DailyReportResponse out = service.approve(reviewer, 50L);
        assertThat(out.status()).isEqualTo(ReportStatus.APPROVED);
        assertThat(r.getReviewedBy().getId()).isEqualTo(6L);
        assertThat(r.getReviewedAt()).isNotNull();
        verify(auditLogService).record(any(), eq("DailyReport"), eq(50L), any());
        assertThatThrownBy(() -> service.approve(reviewer, 50L)).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> service.requestCorrection(reviewer, 50L, "x")).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void correctionThenResubmissionByAnotherSupervisorKeepsTheOriginalSubmitter() {
        DailyReport r = stored(ReportStatus.SUBMITTED, 3);
        service.requestCorrection(reviewer, 50L, "Add the after photos");
        assertThat(r.getStatus()).isEqualTo(ReportStatus.CORRECTION_REQUESTED);
        assertThat(r.getReviewNote()).isEqualTo("Add the after photos");
        verify(notificationService).create(any(), any(), any(), any(), eq(5L));
        service.update(additional, 50L, body(today, List.of(), List.of()));
        assertThat(r.getStatus()).isEqualTo(ReportStatus.SUBMITTED);
        assertThat(r.getReviewedBy()).isNull();
        assertThat(r.getReviewNote()).isNull();
        assertThat(r.getSubmittedBy().getId()).isEqualTo(3L);
        assertThat(r.getLastEditedBy().getId()).isEqualTo(4L);
    }

    @Test
    void unassignedSupervisorCannotReadReportsButReviewerAndAssignedCan() {
        stored(ReportStatus.SUBMITTED, 3);
        assertThatThrownBy(() -> service.get(stranger, 50L)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.get(plain, 50L)).isInstanceOf(UnauthorizedActionException.class);
        assertThat(service.get(additional, 50L).id()).isEqualTo(50L);
        assertThat(service.get(reviewer, 50L).id()).isEqualTo(50L);
    }
}
