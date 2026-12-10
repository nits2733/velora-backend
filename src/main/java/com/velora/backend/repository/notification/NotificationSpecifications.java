package com.velora.backend.repository.notification;

import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.notification.Notification;
import com.velora.backend.entity.notification.NotificationType;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.Collection;

public final class NotificationSpecifications {

    private NotificationSpecifications() {
    }

    public static Specification<Notification> forRecipient(Long userId) {
        return (root, query, cb) -> cb.equal(root.get("recipient").get("id"), userId);
    }

    public static Specification<Notification> ofTypes(Collection<NotificationType> types) {
        return (root, query, cb) -> types == null || types.isEmpty() ? null : root.get("type").in(types);
    }

    public static Specification<Notification> unreadOnly(boolean unread) {
        return (root, query, cb) -> unread ? cb.isFalse(root.<Boolean>get("read")) : null;
    }

    /** Notifications about an urgent booking (notification keeps only the booking id, so this is a subquery). */
    public static Specification<Notification> aboutUrgentBooking(boolean urgent) {
        return (root, query, cb) -> {
            if (!urgent) {
                return null;
            }
            Subquery<Long> booking = query.subquery(Long.class);
            var b = booking.from(Booking.class);
            booking.select(b.<Long>get("id")).where(cb.equal(b.get("id"), root.get("relatedBookingId")),
                    cb.isTrue(b.<Boolean>get("urgent")));
            return cb.exists(booking);
        };
    }

    public static Specification<Notification> createdBetween(Instant from, Instant before) {
        return (root, query, cb) -> cb.and(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), from),
                cb.lessThan(root.<Instant>get("createdAt"), before));
    }
}
