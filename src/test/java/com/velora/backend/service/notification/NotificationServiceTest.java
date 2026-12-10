package com.velora.backend.service.notification;

import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.config.NotificationProperties;
import com.velora.backend.dto.notification.NotificationFilter;
import com.velora.backend.dto.notification.NotificationResponse;
import com.velora.backend.dto.notification.NotificationSummaryResponse;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.notification.Notification;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.notification.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    @Mock private NotificationRepository notificationRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private PushDispatcher pushDispatcher;
    @Mock private com.velora.backend.repository.user.AdminSettingsRepository adminSettingsRepository;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notificationRepository, bookingRepository, new NotificationProperties(), pushDispatcher, adminSettingsRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void rowsCarryTheBookingFactsAndAnSlaDeadlineOnlyForUrgentUnassignedBookings() {
        Booking urgent = Booking.builder().id(8492L).urgent(true).status(BookingStatus.PENDING_ASSIGNMENT)
                .category(Category.builder().id(1L).name("Plumbing").build())
                .createdAt(Instant.parse("2026-12-10T09:50:00Z")).build();
        Booking assigned = Booking.builder().id(8487L).urgent(true).status(BookingStatus.PENDING)
                .createdAt(Instant.parse("2026-12-10T09:00:00Z")).build();
        Notification a = Notification.builder().id(1L).type(NotificationType.BOOKING_NEW_REQUEST).title("t").body("b")
                .relatedBookingId(8492L).createdAt(NOW).build();
        Notification b = Notification.builder().id(2L).type(NotificationType.ASSIGNMENT_DECLINED).title("t").body("b")
                .relatedBookingId(8487L).declineReason("Too far").createdAt(NOW).build();
        Notification c = Notification.builder().id(3L).type(NotificationType.PROFESSIONAL_SIGNUP).title("t").body("b")
                .createdAt(NOW).build();
        when(notificationRepository.findAll(any(Specification.class), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(a, b, c)));
        when(bookingRepository.findWithCategoryByIdIn(any())).thenReturn(List.of(urgent, assigned));

        List<NotificationResponse> rows = service.list(7L, NotificationFilter.none(), PageRequest.of(0, 20)).content();

        assertThat(rows.get(0).bookingRef()).isEqualTo("GRV-8492");
        assertThat(rows.get(0).urgent()).isTrue();
        assertThat(rows.get(0).categoryName()).isEqualTo("Plumbing");
        assertThat(rows.get(0).slaDueAt()).isEqualTo(Instant.parse("2026-12-10T10:20:00Z"));
        assertThat(rows.get(1).slaDueAt()).isNull();             // already assigned: no countdown
        assertThat(rows.get(1).bookingStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(rows.get(1).declineReason()).isEqualTo("Too far");
        assertThat(rows.get(2).bookingRef()).isNull();
        assertThat(rows.get(2).urgent()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void summaryReportsEveryCardWithTheConfiguredWindow() {
        when(notificationRepository.countByRecipientIdAndReadFalse(7L)).thenReturn(4L);
        when(notificationRepository.count(any(Specification.class))).thenReturn(2L);
        when(bookingRepository.countByUrgentTrueAndStatus(BookingStatus.PENDING_ASSIGNMENT)).thenReturn(3L);
        when(bookingRepository.countByUrgentTrueAndStatusAndCreatedAtBefore(BookingStatus.PENDING_ASSIGNMENT,
                NOW.minus(Duration.ofMinutes(30)))).thenReturn(1L);
        when(bookingRepository.count(any(Specification.class))).thenReturn(5L);

        NotificationSummaryResponse s = service.summary(7L, "Asia/Kolkata", NOW);

        assertThat(s).isEqualTo(new NotificationSummaryResponse(4, 3, 1, 30, 5, 2));
    }

    @Test
    void anUnknownZoneIsRefused() {
        assertThatThrownBy(() -> service.summary(7L, "Mars/Base", NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    private static User adminUser() {
        return User.builder().id(1L).role(Role.ADMIN).build();
    }

    @Test
    void anAdminWhoMutedSignupAlertsDoesNotGetThem() {
        when(adminSettingsRepository.findById(1L)).thenReturn(java.util.Optional.of(
                com.velora.backend.entity.user.AdminSettings.builder().userId(1L).notifyProfessionalSignups(false).build()));

        service.create(adminUser(), NotificationType.PROFESSIONAL_SIGNUP, "t", "b", null);

        org.mockito.Mockito.verifyNoInteractions(notificationRepository, pushDispatcher);
    }

    @Test
    void mutingSlaAlertsLeavesSignupAlertsAndOtherTypesFlowing() {
        com.velora.backend.entity.user.AdminSettings muted =
                com.velora.backend.entity.user.AdminSettings.builder().userId(1L).notifySlaAlerts(false).build();
        when(adminSettingsRepository.findById(1L)).thenReturn(java.util.Optional.of(muted));

        service.create(adminUser(), NotificationType.URGENT_SLA_BREACHED, "t", "b", 5L);   // muted
        service.create(adminUser(), NotificationType.PROFESSIONAL_SIGNUP, "t", "b", null); // still on
        service.create(adminUser(), NotificationType.BOOKING_CANCELLED, "t", "b", 5L);     // never mutable

        org.mockito.Mockito.verify(notificationRepository, org.mockito.Mockito.times(2))
                .save(any(com.velora.backend.entity.notification.Notification.class));
    }

    @Test
    void anAdminWithNoSettingsRowGetsEverything() {
        when(adminSettingsRepository.findById(1L)).thenReturn(java.util.Optional.empty());

        service.create(adminUser(), NotificationType.URGENT_SLA_BREACHED, "t", "b", 5L);

        org.mockito.Mockito.verify(notificationRepository).save(any(com.velora.backend.entity.notification.Notification.class));
    }
}
