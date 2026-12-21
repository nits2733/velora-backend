package com.velora.backend.service.sitevisit;

import com.velora.backend.dto.sitevisit.CustomerSiteVisitResponse;
import com.velora.backend.dto.sitevisit.MeasurementRequest;
import com.velora.backend.dto.sitevisit.RescheduleSiteVisitRequest;
import com.velora.backend.dto.sitevisit.ScheduleSiteVisitRequest;
import com.velora.backend.dto.sitevisit.SiteVisitMediaRequest;
import com.velora.backend.dto.sitevisit.SiteVisitRecordRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.sitevisit.MeasurementUnit;
import com.velora.backend.entity.sitevisit.SiteVisit;
import com.velora.backend.entity.sitevisit.SiteVisitMediaType;
import com.velora.backend.entity.sitevisit.SiteVisitStatus;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.sitevisit.SiteVisitMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.sitevisit.SiteVisitRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.media.ImageUrlPolicy;
import com.velora.backend.service.notification.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SiteVisitServiceTest {

    @Mock private SiteVisitRepository siteVisitRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationService notificationService;
    @Mock private ImageUrlPolicy imageUrlPolicy;

    private SiteVisitService service;

    private final User customer = User.builder().id(10L).fullName("Cust").email("c@x.test").role(Role.CUSTOMER).build();
    private final User supervisor = staffUser(20L, "Sam Supervisor", Permission.SUPERVISE_PROJECTS);
    private final User otherStaff = staffUser(21L, "Other", Permission.MANAGE_CUSTOMERS);
    private final User admin = User.builder().id(1L).fullName("Admin").email("a@x.test").role(Role.ADMIN).build();
    private final Booking booking = Booking.builder().id(100L).customer(customer).status(BookingStatus.PENDING)
            .location("Pune").build();

    private final UserPrincipal adminP = UserPrincipal.fromEntity(admin);
    private final UserPrincipal supervisorP = UserPrincipal.fromEntity(supervisor);
    private final UserPrincipal otherP = UserPrincipal.fromEntity(otherStaff);

    private static User staffUser(Long id, String name, Permission... perms) {
        return User.builder().id(id).fullName(name).email(name.replace(' ', '.') + "@x.test").role(Role.STAFF)
                .permissions(new HashSet<>(Set.of(perms))).build();
    }

    @BeforeEach
    void setUp() {
        service = new SiteVisitService(siteVisitRepository, bookingRepository, userRepository,
                new SiteVisitMapper(), notificationService, imageUrlPolicy);
    }

    private SiteVisit visit(SiteVisitStatus status) {
        return SiteVisit.builder().id(5L).booking(booking).visitor(supervisor).scheduledAt(Instant.now().plus(Duration.ofDays(1)))
                .status(status).createdBy(admin).build();
    }

    private ScheduleSiteVisitRequest request(Instant when) {
        return new ScheduleSiteVisitRequest(100L, 20L, when);
    }

    private void stubSchedule() {
        when(bookingRepository.findById(100L)).thenReturn(Optional.of(booking));
        when(userRepository.findWithPermissionsById(20L)).thenReturn(Optional.of(supervisor));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(siteVisitRepository.save(any(SiteVisit.class))).thenAnswer(i -> {
            SiteVisit v = i.getArgument(0);
            v.setId(5L);
            return v;
        });
    }

    // ---- scheduling

    @Test
    void schedulingNeedsThePermission() {
        assertThatThrownBy(() -> service.schedule(otherP, 100L, request(Instant.now().plusSeconds(3600))))
                .isInstanceOf(UnauthorizedActionException.class);
        verifyNoInteractions(siteVisitRepository, notificationService);
    }

    @Test
    void schedulingTellsTheCustomerAndTheVisitor() {
        stubSchedule();
        var response = service.schedule(adminP, 100L, request(Instant.now().plusSeconds(3600)));

        assertThat(response.status()).isEqualTo(SiteVisitStatus.SCHEDULED);
        assertThat(response.visitorName()).isEqualTo("Sam Supervisor");
        verify(notificationService).create(eq(customer), eq(NotificationType.SITE_VISIT_SCHEDULED), any(), any(), eq(100L));
        verify(notificationService).create(eq(supervisor), eq(NotificationType.SITE_VISIT_ASSIGNED), any(), any(), eq(100L));
    }

    @Test
    void aVisitCannotBeBookedInThePast() {
        when(bookingRepository.findById(100L)).thenReturn(Optional.of(booking));
        assertThatThrownBy(() -> service.schedule(adminP, 100L, request(Instant.now().minus(Duration.ofHours(1)))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("future");
    }

    @Test
    void aCancelledRequestCannotGetAVisit() {
        booking.setStatus(BookingStatus.CANCELLED);
        when(bookingRepository.findById(100L)).thenReturn(Optional.of(booking));
        assertThatThrownBy(() -> service.schedule(adminP, 100L, request(Instant.now().plusSeconds(3600))))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void aSecondLiveVisitForTheSameRequestIsRefused() {
        when(bookingRepository.findById(100L)).thenReturn(Optional.of(booking));
        when(siteVisitRepository.existsByBookingIdAndStatus(100L, SiteVisitStatus.SCHEDULED)).thenReturn(true);
        assertThatThrownBy(() -> service.schedule(adminP, 100L, request(Instant.now().plusSeconds(3600))))
                .isInstanceOf(InvalidStateTransitionException.class).hasMessageContaining("Reschedule");
    }

    @Test
    void theVisitorMustBeASupervisorOrTechnicalPerson() {
        when(bookingRepository.findById(100L)).thenReturn(Optional.of(booking));
        when(userRepository.findWithPermissionsById(21L)).thenReturn(Optional.of(otherStaff));
        assertThatThrownBy(() -> service.schedule(adminP, 100L,
                new ScheduleSiteVisitRequest(100L, 21L, Instant.now().plusSeconds(3600))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("supervisor or technical");
    }

    @Test
    void aSuspendedSupervisorCannotBeAssigned() {
        supervisor.setAccountStatus(AccountStatus.SUSPENDED);
        when(bookingRepository.findById(100L)).thenReturn(Optional.of(booking));
        when(userRepository.findWithPermissionsById(20L)).thenReturn(Optional.of(supervisor));
        assertThatThrownBy(() -> service.schedule(adminP, 100L, request(Instant.now().plusSeconds(3600))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reschedulingMovesTheTimeAndTellsTheCustomer() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));
        Instant newTime = Instant.now().plus(Duration.ofDays(3));

        service.reschedule(adminP, 5L, new RescheduleSiteVisitRequest(newTime, null));

        assertThat(v.getScheduledAt()).isEqualTo(newTime);
        verify(notificationService).create(eq(customer), eq(NotificationType.SITE_VISIT_RESCHEDULED), any(), any(), eq(100L));
    }

    @Test
    void aCompletedVisitCannotBeRescheduledOrCancelled() {
        SiteVisit v = visit(SiteVisitStatus.COMPLETED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));
        assertThatThrownBy(() -> service.reschedule(adminP, 5L, new RescheduleSiteVisitRequest(Instant.now().plusSeconds(9999), null)))
                .isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> service.cancel(adminP, 5L, "x")).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void cancellingKeepsTheReasonInternal() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));

        service.cancel(adminP, 5L, "Customer abroad");

        assertThat(v.getStatus()).isEqualTo(SiteVisitStatus.CANCELLED);
        assertThat(v.getCancellationReason()).isEqualTo("Customer abroad");
        verify(notificationService).create(eq(customer), eq(NotificationType.SITE_VISIT_CANCELLED), any(),
                org.mockito.ArgumentMatchers.argThat(body -> !body.contains("abroad")), eq(100L));
    }

    // ---- recording

    @Test
    void theAssignedVisitorCanRecordButOtherStaffCannot() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));

        var saved = service.saveRecord(supervisorP, 5L, new SiteVisitRecordRequest("Wants teak", "Damp on north wall", "Need waterproofing"));
        assertThat(saved.inspectionReport()).isEqualTo("Damp on north wall");
        assertThat(saved.technicalHandoff()).isEqualTo("Need waterproofing");

        assertThatThrownBy(() -> service.saveRecord(otherP, 5L, new SiteVisitRecordRequest("x", "y", "z")))
                .isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void aSchedulerMayRecordOnSomeoneElsesVisit() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));
        assertThat(service.saveRecord(adminP, 5L, new SiteVisitRecordRequest(null, "r", null)).inspectionReport()).isEqualTo("r");
    }

    @Test
    void aMeasurementNeedsAtLeastOneDimension() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));
        assertThatThrownBy(() -> service.addMeasurement(supervisorP, 5L,
                new MeasurementRequest("Living room", null, null, null, MeasurementUnit.FT, null)))
                .isInstanceOf(IllegalArgumentException.class);

        var ok = service.addMeasurement(supervisorP, 5L,
                new MeasurementRequest(" Living room ", new BigDecimal("12.5"), new BigDecimal("10"), null, MeasurementUnit.FT, null));
        assertThat(ok.measurements()).hasSize(1);
        assertThat(ok.measurements().get(0).areaLabel()).isEqualTo("Living room");
    }

    @Test
    void videoIsRefusedUntilVideoUploadExists() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));
        assertThatThrownBy(() -> service.addMedia(supervisorP, 5L,
                new SiteVisitMediaRequest(SiteVisitMediaType.VIDEO, "https://x/y.mp4", null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Video");
        verify(imageUrlPolicy, never()).requireOwnImage(any(), any());
    }

    @Test
    void aPhotoMustBeAnImageThisAppUploaded() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));
        org.mockito.Mockito.doThrow(new IllegalArgumentException("url must be an image uploaded through the app"))
                .when(imageUrlPolicy).requireOwnImage("https://evil.test/a.png", "url");
        assertThatThrownBy(() -> service.addMedia(supervisorP, 5L,
                new SiteVisitMediaRequest(SiteVisitMediaType.PHOTO, "https://evil.test/a.png", null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(v.getMedia()).isEmpty();
    }

    @Test
    void completingNeedsTheInspectionReport() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));
        assertThatThrownBy(() -> service.complete(supervisorP, 5L)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("inspection report");

        v.setInspectionReport("All good");
        var done = service.complete(supervisorP, 5L);
        assertThat(done.status()).isEqualTo(SiteVisitStatus.COMPLETED);
        assertThat(done.completedAt()).isNotNull();
        verify(notificationService).create(eq(customer), eq(NotificationType.SITE_VISIT_COMPLETED), any(), any(), eq(100L));
    }

    @Test
    void aCompletedVisitIsLocked() {
        SiteVisit v = visit(SiteVisitStatus.COMPLETED);
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(v));
        assertThatThrownBy(() -> service.saveRecord(supervisorP, 5L, new SiteVisitRecordRequest("a", "b", "c")))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    // ---- reading

    @Test
    void aVisitorOnlyListsTheirOwnVisitsEvenIfTheyAskForAnother() {
        when(siteVisitRepository.findByVisitorId(eq(20L), any())).thenReturn(new PageImpl<>(List.of(visit(SiteVisitStatus.SCHEDULED))));
        service.list(supervisorP, null, 999L, PageRequest.of(0, 20));
        verify(siteVisitRepository).findByVisitorId(eq(20L), any());
        verify(siteVisitRepository, never()).findAllBy(any());
    }

    @Test
    void aSchedulerListsEverything() {
        when(siteVisitRepository.findAllBy(any())).thenReturn(new PageImpl<>(List.of(visit(SiteVisitStatus.SCHEDULED))));
        assertThat(service.list(adminP, null, null, PageRequest.of(0, 20)).content()).hasSize(1);
    }

    @Test
    void anUnrelatedStaffMemberCannotOpenAVisit() {
        when(siteVisitRepository.findWithDetailsById(5L)).thenReturn(Optional.of(visit(SiteVisitStatus.SCHEDULED)));
        assertThatThrownBy(() -> service.get(otherP, 5L)).isInstanceOf(UnauthorizedActionException.class);
    }

    // ---- customer view

    @Test
    void theCustomerSeesOnlyTimeVisitorAndStatus() {
        SiteVisit v = visit(SiteVisitStatus.SCHEDULED);
        v.setInspectionReport("secret");
        when(bookingRepository.findById(100L)).thenReturn(Optional.of(booking));
        when(siteVisitRepository.findByBookingIdOrderByScheduledAtDesc(100L)).thenReturn(List.of(v));

        List<CustomerSiteVisitResponse> seen = service.forCustomer(10L, 100L);

        assertThat(seen).hasSize(1);
        assertThat(seen.get(0).visitorName()).isEqualTo("Sam Supervisor");
        assertThat(CustomerSiteVisitResponse.class.getRecordComponents()).extracting("name")
                .containsExactly("id", "scheduledAt", "visitorName", "status");
    }

    @Test
    void anotherCustomerGetsNotFound() {
        when(bookingRepository.findById(100L)).thenReturn(Optional.of(booking));
        assertThatThrownBy(() -> service.forCustomer(77L, 100L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(siteVisitRepository);
    }
}
