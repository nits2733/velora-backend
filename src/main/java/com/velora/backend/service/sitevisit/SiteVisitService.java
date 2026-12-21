package com.velora.backend.service.sitevisit;

import com.velora.backend.aspect.Audited;
import com.velora.backend.dto.sitevisit.CustomerSiteVisitResponse;
import com.velora.backend.dto.sitevisit.EnquirySummaryResponse;
import com.velora.backend.dto.sitevisit.MeasurementRequest;
import com.velora.backend.dto.sitevisit.RescheduleSiteVisitRequest;
import com.velora.backend.dto.sitevisit.ScheduleSiteVisitRequest;
import com.velora.backend.dto.sitevisit.SiteVisitListItemResponse;
import com.velora.backend.dto.sitevisit.SiteVisitMediaRequest;
import com.velora.backend.dto.sitevisit.SiteVisitRecordRequest;
import com.velora.backend.dto.sitevisit.SiteVisitResponse;
import com.velora.backend.dto.sitevisit.VisitorOptionResponse;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.sitevisit.SiteVisit;
import com.velora.backend.entity.sitevisit.SiteVisitMeasurement;
import com.velora.backend.entity.sitevisit.SiteVisitMedia;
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
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Site visits: Admin (or anyone holding {@link Permission#SCHEDULE_SITE_VISITS}) schedules, moves and cancels them;
 * the assigned visitor, or a scheduler, records what was found. The record is internal. The customer is told the
 * date, time, visitor and status and nothing else (D7, FR-SV-04), and has no way to change a visit (FR-SV-05).
 */
@Service
@RequiredArgsConstructor
public class SiteVisitService {

    /** A visit may be booked a few minutes "in the past" so a form left open for a moment does not fail. */
    private static final Duration SCHEDULING_GRACE = Duration.ofMinutes(5);
    private static final ZoneId OPS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE d MMM yyyy, h:mm a", Locale.ENGLISH);

    private final SiteVisitRepository siteVisitRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final SiteVisitMapper mapper;
    private final NotificationService notificationService;
    private final ImageUrlPolicy imageUrlPolicy;

    // ---------------------------------------------------------------- scheduling (SCHEDULE_SITE_VISITS)

    @Transactional(readOnly = true)
    public EnquirySummaryResponse enquirySummary(UserPrincipal actor, Long bookingId) {
        requireScheduler(actor);
        return mapper.toEnquirySummary(loadBooking(bookingId));
    }

    /** Active internal accounts that can carry out a visit: supervisors and technical (estimate-input) staff. */
    @Transactional(readOnly = true)
    public List<VisitorOptionResponse> eligibleVisitors(UserPrincipal actor) {
        requireScheduler(actor);
        return userRepository.findByRoleIn(List.of(Role.ADMIN, Role.STAFF), Pageable.unpaged()).stream()
                .filter(this::canVisit)
                .map(mapper::toVisitorOption)
                .toList();
    }

    @Transactional
    @Audited(action = AuditAction.SITE_VISIT_SCHEDULED, targetType = "BOOKING", targetIdArg = 1,
            summary = "Scheduled a site visit for request #{1}")
    public SiteVisitResponse schedule(UserPrincipal actor, Long bookingId, ScheduleSiteVisitRequest request) {
        requireScheduler(actor);
        Booking booking = loadBooking(bookingId);
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.COMPLETED) {
            throw new InvalidStateTransitionException("A site visit cannot be scheduled for a "
                    + booking.getStatus().name().toLowerCase(Locale.ROOT) + " request");
        }
        requireFuture(request.scheduledAt());
        if (siteVisitRepository.existsByBookingIdAndStatus(bookingId, SiteVisitStatus.SCHEDULED)) {
            throw new InvalidStateTransitionException(
                    "This request already has a scheduled site visit. Reschedule it instead");
        }
        User visitor = loadEligibleVisitor(request.visitorId());
        User creator = loadUser(actor.getId());

        SiteVisit visit = siteVisitRepository.save(SiteVisit.builder()
                .booking(booking).visitor(visitor).scheduledAt(request.scheduledAt())
                .status(SiteVisitStatus.SCHEDULED).createdBy(creator).build());

        notifyCustomer(visit, NotificationType.SITE_VISIT_SCHEDULED, "Site visit scheduled",
                "Your site visit is scheduled for " + format(visit.getScheduledAt()) + ". "
                        + visitor.getFullName() + " will visit.");
        notifyVisitor(visit, "Site visit assigned",
                "Visit #" + visit.getId() + " on " + format(visit.getScheduledAt()) + " has been assigned to you.");
        return mapper.toResponse(visit);
    }

    @Transactional
    @Audited(action = AuditAction.SITE_VISIT_RESCHEDULED, targetType = "SITE_VISIT", targetIdArg = 1,
            summary = "Rescheduled site visit #{1}")
    public SiteVisitResponse reschedule(UserPrincipal actor, Long visitId, RescheduleSiteVisitRequest request) {
        requireScheduler(actor);
        SiteVisit visit = load(visitId);
        requireScheduled(visit, "rescheduled");
        requireFuture(request.scheduledAt());
        boolean visitorChanged = request.visitorId() != null && !request.visitorId().equals(visit.getVisitor().getId());
        if (visitorChanged) {
            visit.setVisitor(loadEligibleVisitor(request.visitorId()));
        }
        visit.setScheduledAt(request.scheduledAt());

        notifyCustomer(visit, NotificationType.SITE_VISIT_RESCHEDULED, "Site visit rescheduled",
                "Your site visit is now scheduled for " + format(visit.getScheduledAt()) + ". "
                        + visit.getVisitor().getFullName() + " will visit.");
        notifyVisitor(visit, "Site visit updated",
                "Visit #" + visit.getId() + " is now on " + format(visit.getScheduledAt()) + ".");
        return mapper.toResponse(visit);
    }

    @Transactional
    @Audited(action = AuditAction.SITE_VISIT_CANCELLED, targetType = "SITE_VISIT", targetIdArg = 1,
            summary = "Cancelled site visit #{1}")
    public SiteVisitResponse cancel(UserPrincipal actor, Long visitId, String reason) {
        requireScheduler(actor);
        SiteVisit visit = load(visitId);
        requireScheduled(visit, "cancelled");
        visit.setStatus(SiteVisitStatus.CANCELLED);
        visit.setCancellationReason(blankToNull(reason));

        // The customer is told it is cancelled, never why: the reason is an internal note.
        notifyCustomer(visit, NotificationType.SITE_VISIT_CANCELLED, "Site visit cancelled",
                "Your site visit planned for " + format(visit.getScheduledAt())
                        + " has been cancelled. We will contact you to arrange a new time.");
        notifyVisitor(visit, "Site visit cancelled", "Visit #" + visit.getId() + " has been cancelled.");
        return mapper.toResponse(visit);
    }

    // ---------------------------------------------------------------- reading (internal)

    /**
     * Schedulers see every visit; anyone else sees only the visits assigned to them. {@code visitorId} narrows
     * the list for a scheduler; for a visitor it is ignored.
     */
    @Transactional(readOnly = true)
    public PageResponse<SiteVisitListItemResponse> list(UserPrincipal actor, SiteVisitStatus status, Long visitorId,
                                                        Pageable pageable) {
        requireInternal(actor);
        Page<SiteVisit> page;
        Long scope = actor.hasPermission(Permission.SCHEDULE_SITE_VISITS) ? visitorId : actor.getId();
        if (scope == null) {
            page = status == null ? siteVisitRepository.findAllBy(pageable)
                    : siteVisitRepository.findByStatus(status, pageable);
        } else {
            page = status == null ? siteVisitRepository.findByVisitorId(scope, pageable)
                    : siteVisitRepository.findByVisitorIdAndStatus(scope, status, pageable);
        }
        return PageResponse.from(page.map(mapper::toListItem));
    }

    @Transactional(readOnly = true)
    public SiteVisitResponse get(UserPrincipal actor, Long visitId) {
        SiteVisit visit = load(visitId);
        requireVisitorOrScheduler(actor, visit);
        return mapper.toResponse(visit);
    }

    // ---------------------------------------------------------------- recording (visitor or scheduler)

    @Transactional
    public SiteVisitResponse saveRecord(UserPrincipal actor, Long visitId, SiteVisitRecordRequest request) {
        SiteVisit visit = load(visitId);
        requireVisitorOrScheduler(actor, visit);
        requireScheduled(visit, "edited");
        visit.setCustomerRequirements(blankToNull(request.customerRequirements()));
        visit.setInspectionReport(blankToNull(request.inspectionReport()));
        visit.setTechnicalHandoff(blankToNull(request.technicalHandoff()));
        return mapper.toResponse(visit);
    }

    @Transactional
    public SiteVisitResponse addMeasurement(UserPrincipal actor, Long visitId, MeasurementRequest request) {
        SiteVisit visit = load(visitId);
        requireVisitorOrScheduler(actor, visit);
        requireScheduled(visit, "edited");
        if (request.length() == null && request.width() == null && request.height() == null) {
            throw new IllegalArgumentException("Enter at least one of length, width or height");
        }
        visit.getMeasurements().add(SiteVisitMeasurement.builder()
                .siteVisit(visit).areaLabel(request.areaLabel().trim())
                .length(request.length()).width(request.width()).height(request.height())
                .unit(request.unit()).notes(blankToNull(request.notes())).build());
        siteVisitRepository.flush();
        return mapper.toResponse(visit);
    }

    @Transactional
    public SiteVisitResponse removeMeasurement(UserPrincipal actor, Long visitId, Long measurementId) {
        SiteVisit visit = load(visitId);
        requireVisitorOrScheduler(actor, visit);
        requireScheduled(visit, "edited");
        if (!visit.getMeasurements().removeIf(m -> m.getId().equals(measurementId))) {
            throw new ResourceNotFoundException("Measurement not found");
        }
        return mapper.toResponse(visit);
    }

    @Transactional
    public SiteVisitResponse addMedia(UserPrincipal actor, Long visitId, SiteVisitMediaRequest request) {
        SiteVisit visit = load(visitId);
        requireVisitorOrScheduler(actor, visit);
        requireScheduled(visit, "edited");
        if (request.type() == SiteVisitMediaType.VIDEO) {
            // Video upload is not built yet (the media service only accepts images), so a video URL cannot be
            // verified as one this app uploaded. Refuse rather than store an unchecked link.
            throw new IllegalArgumentException("Video upload is not available yet. Attach photos for now");
        }
        imageUrlPolicy.requireOwnImage(request.url(), "url");
        visit.getMedia().add(SiteVisitMedia.builder()
                .siteVisit(visit).mediaType(request.type()).url(request.url().trim())
                .caption(blankToNull(request.caption())).uploadedBy(loadUser(actor.getId())).build());
        siteVisitRepository.flush();
        return mapper.toResponse(visit);
    }

    @Transactional
    public SiteVisitResponse removeMedia(UserPrincipal actor, Long visitId, Long mediaId) {
        SiteVisit visit = load(visitId);
        requireVisitorOrScheduler(actor, visit);
        requireScheduled(visit, "edited");
        if (!visit.getMedia().removeIf(m -> m.getId().equals(mediaId))) {
            throw new ResourceNotFoundException("Media not found");
        }
        return mapper.toResponse(visit);
    }

    /** Completing the visit is workflow stage 4. It needs the inspection report (A4); measurements and photos are encouraged, not forced. */
    @Transactional
    @Audited(action = AuditAction.SITE_VISIT_COMPLETED, targetType = "SITE_VISIT", targetIdArg = 1,
            summary = "Completed site visit #{1}")
    public SiteVisitResponse complete(UserPrincipal actor, Long visitId) {
        SiteVisit visit = load(visitId);
        requireVisitorOrScheduler(actor, visit);
        requireScheduled(visit, "completed");
        if (visit.getInspectionReport() == null || visit.getInspectionReport().isBlank()) {
            throw new IllegalArgumentException("Write the inspection report before completing the visit");
        }
        visit.setStatus(SiteVisitStatus.COMPLETED);
        visit.setCompletedAt(Instant.now());

        notifyCustomer(visit, NotificationType.SITE_VISIT_COMPLETED, "Site visit completed",
                "Your site visit has been completed. We will prepare your quotation next.");
        return mapper.toResponse(visit);
    }

    // ---------------------------------------------------------------- customer view

    /** Only the request's own customer; and only date, time, visitor name and status. */
    @Transactional(readOnly = true)
    public List<CustomerSiteVisitResponse> forCustomer(Long customerId, Long bookingId) {
        Booking booking = loadBooking(bookingId);
        if (!booking.getCustomer().getId().equals(customerId)) {
            // Same answer as an unknown id, so ids of other customers' requests cannot be probed.
            throw new ResourceNotFoundException("Booking not found");
        }
        return siteVisitRepository.findByBookingIdOrderByScheduledAtDesc(bookingId).stream()
                .map(mapper::toCustomerView).toList();
    }

    // ---------------------------------------------------------------- helpers

    private SiteVisit load(Long id) {
        return siteVisitRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Site visit not found"));
    }

    private Booking loadBooking(Long id) {
        return bookingRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
    }

    private User loadUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private User loadEligibleVisitor(Long id) {
        User user = userRepository.findWithPermissionsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Visitor not found"));
        if (!canVisit(user)) {
            throw new IllegalArgumentException(
                    "The visitor must be an active supervisor or technical team member");
        }
        return user;
    }

    private boolean canVisit(User user) {
        if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
            return false;
        }
        Hibernate.initialize(user.getPermissions());
        UserPrincipal p = UserPrincipal.fromEntity(user);
        return p.isInternal()
                && (p.hasPermission(Permission.SUPERVISE_PROJECTS) || p.hasPermission(Permission.PROVIDE_ESTIMATE_INPUT));
    }

    private void requireInternal(UserPrincipal actor) {
        if (!actor.isInternal()) {
            throw new UnauthorizedActionException("Not allowed");
        }
    }

    private void requireScheduler(UserPrincipal actor) {
        if (!actor.hasPermission(Permission.SCHEDULE_SITE_VISITS)) {
            throw new UnauthorizedActionException("You are not allowed to schedule site visits");
        }
    }

    private void requireVisitorOrScheduler(UserPrincipal actor, SiteVisit visit) {
        requireInternal(actor);
        boolean assigned = visit.getVisitor().getId().equals(actor.getId());
        if (!assigned && !actor.hasPermission(Permission.SCHEDULE_SITE_VISITS)) {
            throw new UnauthorizedActionException("This site visit is not assigned to you");
        }
    }

    private void requireScheduled(SiteVisit visit, String verb) {
        if (visit.getStatus() != SiteVisitStatus.SCHEDULED) {
            throw new InvalidStateTransitionException("A " + visit.getStatus().name().toLowerCase(Locale.ROOT)
                    + " site visit cannot be " + verb);
        }
    }

    private void requireFuture(Instant when) {
        if (when.isBefore(Instant.now().minus(SCHEDULING_GRACE))) {
            throw new IllegalArgumentException("The visit time must be in the future");
        }
    }

    private void notifyCustomer(SiteVisit visit, NotificationType type, String title, String body) {
        notificationService.create(visit.getBooking().getCustomer(), type, title, body, visit.getBooking().getId());
    }

    private void notifyVisitor(SiteVisit visit, String title, String body) {
        notificationService.create(visit.getVisitor(), NotificationType.SITE_VISIT_ASSIGNED, title, body,
                visit.getBooking().getId());
    }

    private static String format(Instant when) {
        return WHEN.format(when.atZone(OPS_ZONE)) + " IST";
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
