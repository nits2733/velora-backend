package com.velora.backend.service.booking;

import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import com.velora.backend.service.notification.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingEventRecorderTest {

    @Mock
    private BookingTimelineEventRepository timelineEventRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private com.velora.backend.repository.user.UserRepository userRepository;

    private BookingEventRecorder recorder;
    private Booking booking;

    @BeforeEach
    void setUp() {
        recorder = new BookingEventRecorder(timelineEventRepository, notificationService, userRepository);
        User customer = User.builder().id(1L).fullName("Cust").role(Role.CUSTOMER).build();
        booking = Booking.builder().id(10L).customer(customer).status(BookingStatus.PENDING).build();
    }

    @Test
    void submittingARequestTellsTheCustomerItArrivedAndTheAdminsThereIsSomethingToAssign() {
        User admin = User.builder().id(7L).fullName("Admin").role(Role.ADMIN).build();
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(java.util.List.of(admin));
        booking.setStatus(BookingStatus.PENDING_ASSIGNMENT);
        booking.setCategory(com.velora.backend.entity.portfolio.Category.builder().id(9L).name("Plumbing").build());

        recorder.recordSubmitted(booking);

        verify(notificationService).create(eq(booking.getCustomer()), eq(NotificationType.BOOKING_SUBMITTED),
                eq("Request received"), org.mockito.ArgumentMatchers.anyString(), eq(10L));
        verify(notificationService).create(eq(admin), eq(NotificationType.BOOKING_NEW_REQUEST),
                eq("New request to assign"), eq("Cust requested Plumbing."), eq(10L));
    }

    @Test
    void anUrgentRequestSaysSoToTheAdmins() {
        User admin = User.builder().id(7L).fullName("Admin").role(Role.ADMIN).build();
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(java.util.List.of(admin));
        booking.setStatus(BookingStatus.PENDING_ASSIGNMENT);
        booking.setUrgent(true);

        recorder.recordSubmitted(booking);

        verify(notificationService).create(eq(admin), eq(NotificationType.BOOKING_NEW_REQUEST),
                eq("Urgent request to assign"), eq("Cust requested Full home project."), eq(10L));
    }

    @Test
    void aCustomerCancellationAlertsEveryAdminWithTheReason() {
        User admin = User.builder().id(7L).fullName("Admin").role(Role.ADMIN).build();
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(java.util.List.of(admin));
        booking.setCancellationReason("Changed my mind");
        booking.setCategory(com.velora.backend.entity.portfolio.Category.builder().id(9L).name("Plumbing").build());

        recorder.recordCancelled(booking, BookingStatus.PENDING_ASSIGNMENT);

        verify(notificationService).create(eq(admin), eq(NotificationType.BOOKING_CANCELLED),
                eq("Customer cancelled Plumbing"), eq("Cust cancelled Plumbing. Reason: Changed my mind"), eq(10L));
    }

    @Test
    void anAdminCancellationDoesNotAlertAdmins() {
        recorder.recordCancelledByAdmin(booking, BookingStatus.PENDING);

        verify(userRepository, org.mockito.Mockito.never()).findByRole(Role.ADMIN);
    }

    @Test
    void aDeclineAlertsAdminsOnlyAndCarriesTheReason() {
        User admin = User.builder().id(7L).fullName("Admin").role(Role.ADMIN).build();
        User pro = User.builder().id(3L).fullName("Vikram Nair").role(Role.PROFESSIONAL).build();
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(java.util.List.of(admin));
        booking.setCategory(com.velora.backend.entity.portfolio.Category.builder().id(9L).name("HVAC").build());

        recorder.recordAssignmentDeclined(booking, pro, "Too far");

        verify(notificationService).create(admin, NotificationType.ASSIGNMENT_DECLINED, "Vikram Nair declined HVAC",
                "Reassignment required for Cust's request.", 10L, "Too far");
        org.mockito.Mockito.verifyNoMoreInteractions(notificationService);
        org.mockito.Mockito.verifyNoInteractions(timelineEventRepository);
    }

    private String timelineNote(BookingStatus from, BookingStatus to) {

        recorder.recordStatusChanged(booking, from, to);
        ArgumentCaptor<BookingTimelineEvent> captor = ArgumentCaptor.forClass(BookingTimelineEvent.class);
        verify(timelineEventRepository).save(captor.capture());
        return captor.getValue().getNote();
    }

    private String notificationBody(BookingStatus from, BookingStatus to) {
        recorder.recordStatusChanged(booking, from, to);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notificationService).create(eq(booking.getCustomer()), eq(NotificationType.BOOKING_STATUS_CHANGED),
                eq("Booking update"), body.capture(), eq(10L));
        return body.getValue();
    }

    @Test
    void confirmedReadsAsPlainEnglishInTheTimelineAndTheNotification() {
        assertThat(timelineNote(BookingStatus.PENDING, BookingStatus.CONFIRMED)).isEqualTo("Professional confirmed");
    }

    @Test
    void confirmedNotificationNamesNoRawEnum() {
        assertThat(notificationBody(BookingStatus.PENDING, BookingStatus.CONFIRMED))
                .isEqualTo("Your professional has confirmed your booking.");
    }

    @Test
    void completedNotificationNamesNoRawEnum() {
        assertThat(notificationBody(BookingStatus.CONFIRMED, BookingStatus.COMPLETED))
                .isEqualTo("Your booking has been marked as completed.");
    }

    @Test
    void aProfessionalCancellationDoesNotClaimWhoCancelled() {
        assertThat(notificationBody(BookingStatus.CONFIRMED, BookingStatus.CANCELLED))
                .isEqualTo("Your booking has been cancelled.");
    }
}
