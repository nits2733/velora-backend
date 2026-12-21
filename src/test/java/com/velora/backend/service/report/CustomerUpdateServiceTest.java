package com.velora.backend.service.report;

import com.velora.backend.dto.report.CustomerProgressUpdateResponse;
import com.velora.backend.dto.report.CustomerUpdateResponse;
import com.velora.backend.dto.report.SaveCustomerUpdateRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.report.CustomerUpdate;
import com.velora.backend.entity.report.DailyReport;
import com.velora.backend.entity.report.DailyReportMedia;
import com.velora.backend.entity.report.MediaPhase;
import com.velora.backend.entity.report.ReportMediaType;
import com.velora.backend.entity.report.ReportStatus;
import com.velora.backend.entity.report.UpdateStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.report.ReportMapper;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.repository.report.CustomerUpdateRepository;
import com.velora.backend.repository.report.DailyReportRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.notification.NotificationService;
import java.lang.reflect.RecordComponent;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerUpdateServiceTest {

    @Mock CustomerUpdateRepository updateRepository;
    @Mock DailyReportRepository reportRepository;
    @Mock ProjectRepository projectRepository;
    @Mock UserRepository userRepository;
    @Mock NotificationService notificationService;
    @Mock AuditLogService auditLogService;

    private CustomerUpdateService service;
    private Project project;
    private DailyReport report;
    private User customer;

    private static UserPrincipal staff(long id, Permission... p) {
        return new UserPrincipal(id, "s" + id + "@t.test", "h", Role.STAFF, false, null, Set.of(p));
    }

    private final UserPrincipal reviewer = staff(6, Permission.REVIEW_DAILY_REPORTS);
    private final UserPrincipal supervisor = staff(3, Permission.SUPERVISE_PROJECTS);

    @BeforeEach
    void setUp() {
        service = new CustomerUpdateService(updateRepository, reportRepository, projectRepository, userRepository, new ReportMapper(), notificationService, auditLogService);
        customer = User.builder().id(100L).fullName("Cust").role(Role.CUSTOMER).build();
        Booking booking = Booking.builder().id(5L).customer(customer).build();
        project = Project.builder().id(9L).projectCode("GV-2026-001").booking(booking).build();
        User sup = User.builder().id(3L).fullName("Sup").build();
        report = DailyReport.builder().id(50L).project(project).reportDate(LocalDate.of(2027, 3, 1)).status(ReportStatus.APPROVED).todaysWork("secret work")
                .issues("INTERNAL ISSUE").materialShortages("INTERNAL SHORTAGE").submittedBy(sup).lastEditedBy(sup).media(new ArrayList<>()).build();
        report.getMedia().add(media(1L, ReportMediaType.PHOTO, "https://c/1.jpg"));
        report.getMedia().add(media(2L, ReportMediaType.PHOTO, "https://c/2.jpg"));
        report.getMedia().add(media(3L, ReportMediaType.VIDEO, "https://c/3.mp4"));
        lenient().when(projectRepository.findWithLockById(9L)).thenReturn(Optional.of(project));
        lenient().when(projectRepository.findByBookingId(5L)).thenReturn(Optional.of(project));
        lenient().when(reportRepository.findById(50L)).thenReturn(Optional.of(report));
        lenient().when(userRepository.getReferenceById(any())).thenAnswer(i -> User.builder().id(i.getArgument(0)).fullName("U" + i.getArgument(0)).build());
        lenient().when(updateRepository.saveAndFlush(any(CustomerUpdate.class))).thenAnswer(i -> { CustomerUpdate u = i.getArgument(0); u.setId(70L); return u; });
    }

    private DailyReportMedia media(long id, ReportMediaType t, String url) {
        return DailyReportMedia.builder().id(id).report(report).mediaType(t).phase(MediaPhase.AFTER).url(url).build();
    }

    private static SaveCustomerUpdateRequest req(String summary, Long... photos) {
        return new SaveCustomerUpdateRequest(50L, summary, "Kitchen tiling underway", List.of(photos));
    }

    private CustomerUpdate stored(UpdateStatus s) {
        CustomerUpdate u = CustomerUpdate.builder().id(70L).project(project).report(report).summary("s").status(s).createdBy(User.builder().id(6L).fullName("R").build()).build();
        if (s != UpdateStatus.DRAFT) {
            u.setPublishedBy(User.builder().id(6L).fullName("R").build());
            u.setPublishedAt(java.time.Instant.now());
        }
        lenient().when(updateRepository.findById(70L)).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    void onlyReviewersMayWriteOrPublish() {
        assertThatThrownBy(() -> service.create(supervisor, 9L, req("Tiling going well"))).isInstanceOf(UnauthorizedActionException.class);
        stored(UpdateStatus.DRAFT);
        assertThatThrownBy(() -> service.publish(supervisor, 70L)).isInstanceOf(UnauthorizedActionException.class);
        verify(notificationService, never()).create(any(), any(), any(), any(), any());
    }

    @Test
    void updateIsWrittenFromApprovedReportsOnly() {
        report.setStatus(ReportStatus.SUBMITTED);
        assertThatThrownBy(() -> service.create(reviewer, 9L, req("x"))).isInstanceOf(InvalidStateTransitionException.class);
        report.setStatus(ReportStatus.CORRECTION_REQUESTED);
        assertThatThrownBy(() -> service.create(reviewer, 9L, req("x"))).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void oneUpdatePerReport() {
        when(updateRepository.findByReportId(50L)).thenReturn(Optional.of(CustomerUpdate.builder().id(1L).build()));
        assertThatThrownBy(() -> service.create(reviewer, 9L, req("x"))).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void reportOfAnotherProjectIsNotFound() {
        Project other = Project.builder().id(10L).build();
        report.setProject(other);
        assertThatThrownBy(() -> service.create(reviewer, 9L, req("x"))).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void adminPicksPhotosOfThatReportOnly_neverVideos() {
        assertThatThrownBy(() -> service.create(reviewer, 9L, req("x", 99L))).hasMessageContaining("does not belong");
        assertThatThrownBy(() -> service.create(reviewer, 9L, req("x", 3L))).hasMessageContaining("photographs");
        CustomerUpdateResponse ok = service.create(reviewer, 9L, req("Tiling going well", 2L));
        assertThat(ok.photos()).extracting(CustomerUpdateResponse.Photo::mediaId).containsExactly(2L);
        assertThat(ok.status()).isEqualTo(UpdateStatus.DRAFT);
    }

    @Test
    void draftIsInvisibleToCustomers() {
        stored(UpdateStatus.DRAFT);
        when(updateRepository.findByProjectIdAndStatus(eq(9L), eq(UpdateStatus.PUBLISHED), any())).thenReturn(new PageImpl<>(List.of()));
        assertThat(service.forCustomer(100L, 5L, PageRequest.of(0, 20)).content()).isEmpty();
    }

    @Test
    void publishNotifiesCustomerRecordsActorAndCannotRepeat() {
        CustomerUpdate u = stored(UpdateStatus.DRAFT);
        CustomerUpdateResponse out = service.publish(reviewer, 70L);
        assertThat(out.status()).isEqualTo(UpdateStatus.PUBLISHED);
        assertThat(u.getPublishedBy().getId()).isEqualTo(6L);
        verify(notificationService).create(eq(customer), any(), any(), any(), eq(5L));
        assertThatThrownBy(() -> service.publish(reviewer, 70L)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void publishedUpdateMustBeWithdrawnBeforeEditing_andOnlyPublishedCanBeWithdrawn() {
        stored(UpdateStatus.PUBLISHED);
        assertThatThrownBy(() -> service.update(reviewer, 70L, req("changed"))).isInstanceOf(InvalidStateTransitionException.class);
        CustomerUpdateResponse w = service.withdraw(reviewer, 70L);
        assertThat(w.status()).isEqualTo(UpdateStatus.WITHDRAWN);
        assertThatThrownBy(() -> service.withdraw(reviewer, 70L)).isInstanceOf(InvalidStateTransitionException.class);
        assertThat(service.update(reviewer, 70L, req("changed", 1L)).summary()).isEqualTo("changed");
    }

    @Test
    void customerOfAnotherRequestGetsNotFound() {
        assertThatThrownBy(() -> service.forCustomer(999L, 5L, PageRequest.of(0, 20))).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void customerResponseCarriesNoInternalFieldAndNoStaffIdentity() {
        CustomerUpdate u = stored(UpdateStatus.PUBLISHED);
        u.getPhotos().add(report.getMedia().get(0));
        CustomerProgressUpdateResponse r = new ReportMapper().toCustomer(u);
        assertThat(r.photos()).hasSize(1);
        List<String> names = new ArrayList<>(Arrays.stream(CustomerProgressUpdateResponse.class.getRecordComponents()).map(RecordComponent::getName).toList());
        names.addAll(Arrays.stream(CustomerProgressUpdateResponse.Photo.class.getRecordComponents()).map(RecordComponent::getName).toList());
        assertThat(names).containsExactlyInAnyOrder("id", "date", "summary", "progressLabel", "publishedAt", "photos", "url", "phase");
        assertThat(r.toString()).doesNotContain("INTERNAL").doesNotContain("secret work").doesNotContain("Sup");
    }
}
