package com.velora.backend.service.notification;

import com.velora.backend.entity.user.Role;
import com.velora.backend.repository.user.AdminSettingsRepository;
import com.velora.backend.config.NotificationProperties;
import com.velora.backend.dto.notification.NotificationFilter;
import com.velora.backend.dto.notification.NotificationResponse;
import com.velora.backend.dto.notification.NotificationSummaryResponse;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.notification.Notification;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.booking.BookingSpecifications;
import com.velora.backend.repository.notification.NotificationRepository;
import com.velora.backend.repository.notification.NotificationSpecifications;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final BookingRepository bookingRepository;
    private final NotificationProperties properties;
    private final PushDispatcher pushDispatcher;
    private final AdminSettingsRepository adminSettingsRepository;

    @Transactional
    public void create(User recipient, NotificationType type, String title, String body, Long relatedBookingId) {
        create(recipient, type, title, body, relatedBookingId, null);
    }

    @Transactional
    public void create(User recipient, NotificationType type, String title, String body, Long relatedBookingId,
                       String declineReason) {
        if (isMutedByAdmin(recipient, type)) {
            return;
        }
        Notification notification = Notification.builder()
                .recipient(recipient)
                .type(type)
                .title(title)
                .body(body)
                .relatedBookingId(relatedBookingId)
                .declineReason(declineReason)
                .read(false)

                .build();
        notificationRepository.save(notification);
        pushAfterCommit(recipient.getId(), title, body, relatedBookingId);
    }

    /** An admin can switch off the sign-up and SLA alerts in Settings; every other alert is always delivered. */
    private boolean isMutedByAdmin(User recipient, NotificationType type) {
        if (recipient.getRole() != Role.ADMIN
                || (type != NotificationType.PROFESSIONAL_SIGNUP && type != NotificationType.URGENT_SLA_BREACHED)) {
            return false;
        }
        return adminSettingsRepository.findById(recipient.getId())
                .map(s -> type == NotificationType.PROFESSIONAL_SIGNUP
                        ? !s.isNotifyProfessionalSignups() : !s.isNotifySlaAlerts())
                .orElse(false);
    }

    /** The phone must not buzz
 for a change that then rolls back, so push only once the transaction commits. */
    private void pushAfterCommit(Long userId, String title, String body, Long relatedBookingId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            pushDispatcher.dispatch(userId, title, body, relatedBookingId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                pushDispatcher.dispatch(userId, title, body, relatedBookingId);
            }
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(Long userId, NotificationFilter filter, Pageable pageable) {
        Specification<Notification> spec = Specification
                .where(NotificationSpecifications.forRecipient(userId))
                .and(NotificationSpecifications.ofTypes(filter.types()))
                .and(NotificationSpecifications.unreadOnly(filter.unreadOnly()))
                .and(NotificationSpecifications.aboutUrgentBooking(filter.urgent()));
        Page<Notification> notifications = notificationRepository.findAll(spec, pageable);

        Set<Long> bookingIds = new HashSet<>();
        notifications.forEach(n -> {
            if (n.getRelatedBookingId() != null) {
                bookingIds.add(n.getRelatedBookingId());
            }
        });
        Map<Long, Booking> bookings = bookingIds.isEmpty() ? Map.of()
                : bookingRepository.findWithCategoryByIdIn(bookingIds).stream()
                        .collect(Collectors.toMap(Booking::getId, Function.identity()));
        return PageResponse.from(notifications.map(n -> toResponse(n, bookings.get(n.getRelatedBookingId()))));
    }

    /** Admin cards: exact counts over everything. */
    @Transactional(readOnly = true)
    public NotificationSummaryResponse summary(Long userId, String zone) {
        return summary(userId, zone, Instant.now());
    }

    NotificationSummaryResponse summary(Long userId, String zone, Instant now) {
        ZoneId zoneId = parseZone(zone);
        Instant startOfToday = now.atZone(zoneId).toLocalDate().atStartOfDay(zoneId).toInstant();
        Instant startOfTomorrow = now.atZone(zoneId).toLocalDate().plusDays(1).atStartOfDay(zoneId).toInstant();
        Duration sla = properties.getUrgentSla();

        long cancellationsToday = notificationRepository.count(Specification
                .where(NotificationSpecifications.forRecipient(userId))
                .and(NotificationSpecifications.ofTypes(List.of(NotificationType.BOOKING_CANCELLED)))
                .and(NotificationSpecifications.createdBetween(startOfToday, startOfTomorrow)));
        return new NotificationSummaryResponse(
                notificationRepository.countByRecipientIdAndReadFalse(userId),
                bookingRepository.countByUrgentTrueAndStatus(BookingStatus.PENDING_ASSIGNMENT),
                bookingRepository.countByUrgentTrueAndStatusAndCreatedAtBefore(
                        BookingStatus.PENDING_ASSIGNMENT, now.minus(sla)),
                sla.toMinutes(),
                bookingRepository.count(BookingSpecifications.awaitingReassignment()),
                cancellationsToday);
    }

    private static ZoneId parseZone(String zone) {
        try {
            return zone == null || zone.isBlank() ? ZoneId.of("UTC") : ZoneId.of(zone.trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + zone);
        }
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notificationRepository.countByRecipientIdAndReadFalse(userId);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notificationRepository.markAllReadForRecipient(userId);
    }

    @Transactional
    public void markRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    private NotificationResponse toResponse(Notification notification, Booking booking) {
        boolean waiting = booking != null && booking.isUrgent() && booking.getStatus() == BookingStatus.PENDING_ASSIGNMENT;
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getRelatedBookingId(),
                notification.isRead(),
                notification.getCreatedAt(),
                booking == null ? null : "GRV-" + booking.getId(),
                booking != null && booking.isUrgent(),
                booking == null || booking.getCategory() == null ? null : booking.getCategory().getName(),
                booking == null ? null : booking.getStatus(),
                waiting ? booking.getCreatedAt().plus(properties.getUrgentSla()) : null,
                notification.getDeclineReason()
        );
    }
}
