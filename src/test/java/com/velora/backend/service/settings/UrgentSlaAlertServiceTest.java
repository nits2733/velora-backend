package com.velora.backend.service.settings;

import com.velora.backend.config.NotificationProperties;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.notification.NotificationService;
import com.velora.backend.service.notification.UrgentSlaAlertService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UrgentSlaAlertServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    @Mock private BookingRepository bookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationService notificationService;

    private UrgentSlaAlertService service() {
        return new UrgentSlaAlertService(bookingRepository, userRepository, notificationService, new NotificationProperties());
    }

    @Test
    void alertsEveryAdminOncePerOverdueBookingAndMarksItSent() {
        Booking overdue = Booking.builder().id(5L).urgent(true).status(BookingStatus.PENDING_ASSIGNMENT)
                .category(Category.builder().name("Plumbing").build()).build();
        User a1 = User.builder().id(1L).role(Role.ADMIN).build();
        User a2 = User.builder().id(2L).role(Role.ADMIN).build();
        when(bookingRepository.findByUrgentTrueAndStatusAndCreatedAtBeforeAndSlaAlertSentAtIsNull(
                BookingStatus.PENDING_ASSIGNMENT, NOW.minusSeconds(30 * 60))).thenReturn(List.of(overdue));
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of(a1, a2));

        assertThat(service().alertOverdue(NOW)).isEqualTo(1);

        verify(notificationService).create(eq(a1), eq(NotificationType.URGENT_SLA_BREACHED), any(), any(), eq(5L));
        verify(notificationService).create(eq(a2), eq(NotificationType.URGENT_SLA_BREACHED), any(), any(), eq(5L));
        assertThat(overdue.getSlaAlertSentAt()).isEqualTo(NOW);
        verify(bookingRepository).saveAll(List.of(overdue));
    }

    @Test
    void nothingOverdueMeansNoQueryForAdminsAndNoAlerts() {
        when(bookingRepository.findByUrgentTrueAndStatusAndCreatedAtBeforeAndSlaAlertSentAtIsNull(any(), any()))
                .thenReturn(List.of());

        assertThat(service().alertOverdue(NOW)).isZero();

        verify(userRepository, never()).findByRole(any());
        verify(notificationService, never()).create(any(), any(), any(), any(), any());
    }
}
