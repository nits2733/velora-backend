package com.velora.backend.service.notification;

import com.velora.backend.config.NotificationProperties;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Raises one alert per urgent request that has waited past the SLA with no professional assigned. Admins who muted
 * "Critical SLA alerts" are skipped inside {@link NotificationService#create}; the booking is still marked so the
 * sweep never revisits it.
 */
@Service
@RequiredArgsConstructor
public class UrgentSlaAlertService {

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final NotificationProperties properties;

    /** @return how many bookings were alerted on */
    @Transactional
    public int alertOverdue(Instant now) {
        Duration sla = properties.getUrgentSla();
        List<Booking> overdue = bookingRepository.findByUrgentTrueAndStatusAndCreatedAtBeforeAndSlaAlertSentAtIsNull(
                BookingStatus.PENDING_ASSIGNMENT, now.minus(sla));
        if (overdue.isEmpty()) {
            return 0;
        }
        List<User> admins = userRepository.findByRole(Role.ADMIN);
        for (Booking booking : overdue) {
            String category = booking.getCategory() == null ? "service" : booking.getCategory().getName();
            for (User admin : admins) {
                notificationService.create(admin, NotificationType.URGENT_SLA_BREACHED,
                        "Urgent request overdue",
                        "GRV-" + booking.getId() + " (" + category + ") has waited over " + sla.toMinutes()
                                + " min with no professional assigned.",
                        booking.getId());
            }
            booking.setSlaAlertSentAt(now);
        }
        bookingRepository.saveAll(overdue);
        return overdue.size();
    }
}
