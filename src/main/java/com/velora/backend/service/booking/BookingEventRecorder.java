package com.velora.backend.service.booking;

import com.velora.backend.service.notification.NotificationService;

import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Side-effect helper called from {@link BookingService} and {@link QuotationService}
 * at the exact points those services already mutate booking/quotation state. Writes
 * both a {@link BookingTimelineEvent} row (so the client can render a real status
 * timeline) and, where relevant, an in-app {@link com.velora.backend.entity.notification.Notification}
 * - one call site, both read-models, always kept in sync. No new transactional
 * boundary: every method here runs inside the caller's existing {@code @Transactional}
 * method.
 */
@Service
@RequiredArgsConstructor
public class BookingEventRecorder {

    private final BookingTimelineEventRepository timelineEventRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;

    @Transactional
    public void recordSubmitted(Booking booking) {
        record(booking, TimelineEventType.SUBMITTED, null, booking.getStatus(), "Request submitted");
        notificationService.create(booking.getCustomer(), NotificationType.BOOKING_SUBMITTED,
                "Request received",
                "Velora will review your request and assign a suitable professional.",
                booking.getId());
        String what = booking.getCategory() != null ? booking.getCategory().getName() : "Full home project";
        String title = booking.isUrgent() ? "Urgent request to assign" : "New request to assign";
        String body = booking.getCustomer().getFullName() + " requested " + what + ".";
        for (User admin : userRepository.findByRole(Role.ADMIN)) {
            notificationService.create(admin, NotificationType.BOOKING_NEW_REQUEST, title, body, booking.getId());
        }
    }

    @Transactional
    public void recordAssigned(Booking booking) {
        record(booking, TimelineEventType.ASSIGNED, BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING,
                "Assigned to " + booking.getProfessional().getFullName());
        notificationService.create(booking.getCustomer(), NotificationType.BOOKING_ASSIGNED,
                "Professional assigned",
                booking.getProfessional().getFullName() + " has been assigned to your project.",
                booking.getId());
        notificationService.create(booking.getProfessional(), NotificationType.BOOKING_ASSIGNED,
                "New booking assigned",
                "You've been assigned a new booking from " + booking.getCustomer().getFullName() + ".",
                booking.getId());
    }

    @Transactional
    public void recordStatusChanged(Booking booking, BookingStatus from, BookingStatus to) {
        TimelineEventType eventType = to == BookingStatus.COMPLETED ? TimelineEventType.COMPLETED
                : TimelineEventType.STATUS_CHANGED;
        record(booking, eventType, from, to, timelineNote(to));
        notificationService.create(booking.getCustomer(), NotificationType.BOOKING_STATUS_CHANGED,
                "Booking update",
                notificationBody(to),
                booking.getId());
    }

    /** Plain-language text for the audit trail; clients should still key their own copy on {@code toStatus}. */
    private static String timelineNote(BookingStatus to) {
        return switch (to) {
            case CONFIRMED -> "Professional confirmed";
            case COMPLETED -> "Work completed";
            case CANCELLED -> "Booking cancelled";
            default -> "Booking updated";
        };
    }

    private static String notificationBody(BookingStatus to) {
        return switch (to) {
            case CONFIRMED -> "Your professional has confirmed your booking.";
            case COMPLETED -> "Your booking has been marked as completed.";
            case CANCELLED -> "Your booking has been cancelled.";
            default -> "There is an update on your booking.";
        };
    }

    @Transactional
    public void recordCancelled(Booking booking, BookingStatus from) {
        record(booking, TimelineEventType.CANCELLED, from, BookingStatus.CANCELLED, "Booking cancelled");
        User professional = booking.getProfessional();
        if (professional != null) {
            notificationService.create(professional, NotificationType.BOOKING_CANCELLED,
                    "Booking cancelled",
                    "A booking assigned to you was cancelled by the customer.",
                    booking.getId());
        }
        String what = whatWasBooked(booking);
        String reason = booking.getCancellationReason() == null ? "" : " Reason: " + booking.getCancellationReason();
        for (User admin : userRepository.findByRole(Role.ADMIN)) {
            notificationService.create(admin, NotificationType.BOOKING_CANCELLED,
                    clip("Customer cancelled " + what, 150),
                    clip(booking.getCustomer().getFullName() + " cancelled " + what + "." + reason, 500),
                    booking.getId());
        }
    }

    /**
     * Admin-only: the professional assigned to this booking turned it down (told to an admin, who recorded it). Nobody
     * else is notified and no timeline event is written, because the timeline is what the customer sees.
     */
    @Transactional
    public void recordAssignmentDeclined(Booking booking, User professional, String reason) {
        String what = whatWasBooked(booking);
        for (User admin : userRepository.findByRole(Role.ADMIN)) {
            notificationService.create(admin, NotificationType.ASSIGNMENT_DECLINED,
                    clip(professional.getFullName() + " declined " + what, 150),
                    clip("Reassignment required for " + booking.getCustomer().getFullName() + "'s request.", 500),
                    booking.getId(), reason);
        }
    }

    private static String whatWasBooked(Booking booking) {
        return booking.getCategory() != null ? booking.getCategory().getName() : "Full home project";
    }

    private static String clip(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 3) + "...";

    }

    /** The customer did not cancel
 this themselves, so unlike {@link #recordCancelled} they are told, too. */
    @Transactional
    public void recordCancelledByAdmin(Booking booking, BookingStatus from) {
        record(booking, TimelineEventType.CANCELLED, from, BookingStatus.CANCELLED, "Cancelled by Velora");
        notificationService.create(booking.getCustomer(), NotificationType.BOOKING_CANCELLED,
                "Request cancelled",
                "Velora has cancelled your request. Open it to see why.",
                booking.getId());
        User professional = booking.getProfessional();
        if (professional != null) {
            notificationService.create(professional, NotificationType.BOOKING_CANCELLED,
                    "Booking cancelled",
                    "A booking assigned to you was cancelled by Velora.",
                    booking.getId());
        }
    }

    /**
     * Logged as an {@code ASSIGNED} event rather than a new type, so existing clients that render the
     * timeline keep working; the note says it was a reassignment.
     */
    @Transactional
    public void recordReassigned(Booking booking, User previous, String reason) {
        String note = "Reassigned from " + previous.getFullName() + " to " + booking.getProfessional().getFullName();
        record(booking, TimelineEventType.ASSIGNED, booking.getStatus(), booking.getStatus(), note);
        notificationService.create(previous, NotificationType.BOOKING_STATUS_CHANGED,
                "Booking reassigned",
                "A booking you were assigned has been given to another professional."
                        + (reason != null ? " Reason: " + reason : ""),
                booking.getId());
        notificationService.create(booking.getProfessional(), NotificationType.BOOKING_ASSIGNED,
                "New booking assigned",
                "You've been assigned a booking from " + booking.getCustomer().getFullName() + ".",
                booking.getId());
        notificationService.create(booking.getCustomer(), NotificationType.BOOKING_ASSIGNED,
                "Professional updated",
                booking.getProfessional().getFullName() + " is now assigned to your project.",
                booking.getId());
    }

    @Transactional
    public void recordQuotationSent(Booking booking) {
        record(booking, TimelineEventType.QUOTATION_SENT, booking.getStatus(), booking.getStatus(), "Quotation sent");
        notificationService.create(booking.getCustomer(), NotificationType.QUOTATION_SENT,
                "Quotation received",
                "You've received a quotation for your booking.",
                booking.getId());
    }

    @Transactional
    public void recordQuotationAccepted(Booking booking) {
        record(booking, TimelineEventType.QUOTATION_ACCEPTED, booking.getStatus(), booking.getStatus(), "Quotation accepted");
        notifyProfessional(booking, NotificationType.QUOTATION_ACCEPTED, "Quotation accepted",
                "The customer accepted your quotation.");
        notifyProjectCreators(booking);
    }

    /**
     * The accepted quotation is the basis of a project, and Admin owns project creation: tell everyone who may create
     * one. Nothing is created automatically (payment and supervisor assignment are separate, deliberate steps).
     */
    private void notifyProjectCreators(Booking booking) {
        java.util.List<User> recipients = new java.util.ArrayList<>(userRepository.findByRole(Role.ADMIN));
        for (User staff : userRepository.findByRole(Role.STAFF)) {
            org.hibernate.Hibernate.initialize(staff.getPermissions());
            if (staff.getAccountStatus() != com.velora.backend.entity.user.AccountStatus.SUSPENDED
                    && com.velora.backend.security.UserPrincipal.fromEntity(staff).hasPermission(com.velora.backend.entity.user.Permission.CREATE_PROJECTS)) {
                recipients.add(staff);
            }
        }
        for (User u : recipients) {
            notificationService.create(u, NotificationType.QUOTATION_ACCEPTED_PROJECT_DUE, "Quotation accepted: create the project",
                    booking.getCustomer().getFullName() + " accepted the quotation for request #" + booking.getId() + ".", booking.getId());
        }
    }

    @Transactional
    public void recordQuotationRejected(Booking booking) {
        record(booking, TimelineEventType.QUOTATION_REJECTED, booking.getStatus(), booking.getStatus(), "Quotation rejected");
        notifyProfessional(booking, NotificationType.QUOTATION_REJECTED, "Quotation rejected",
                "The customer rejected your quotation.");
    }

    private void notifyProfessional(Booking booking, NotificationType type, String title, String body) {
        User professional = booking.getProfessional();
        if (professional != null) {
            notificationService.create(professional, type, title, body, booking.getId());
        }
    }

    private void record(Booking booking, TimelineEventType eventType, BookingStatus from, BookingStatus to, String note) {
        timelineEventRepository.save(BookingTimelineEvent.builder()
                .booking(booking)
                .eventType(eventType)
                .fromStatus(from)
                .toStatus(to)
                .note(note)
                .build());
    }
}
