package com.velora.backend.service.booking;

import com.velora.backend.aspect.Audited;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.dto.booking.AdminBookingFilter;
import com.velora.backend.dto.booking.AssignmentDeclineResponse;
import com.velora.backend.dto.booking.BookingCountsResponse;
import com.velora.backend.dto.booking.BookingRequest;
import com.velora.backend.dto.booking.BookingResponse;
import com.velora.backend.dto.booking.BookingTimelineEventResponse;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingAssignmentDecline;
import com.velora.backend.entity.booking.BookingInspirationImage;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.CancellationReasonCode;
import com.velora.backend.entity.booking.CancelledBy;

import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.booking.BookingMapper;
import com.velora.backend.repository.booking.BookingAssignmentDeclineRepository;
import com.velora.backend.repository.booking.BookingInspirationImageRepository;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.booking.BookingSpecifications;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.review.ReviewRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.util.PageResponse;
import com.velora.backend.util.Text;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final com.velora.backend.service.media.ImageUrlPolicy imageUrlPolicy;

    private static final Set<BookingStatus> CANCELLABLE_STATUSES =
            Set.of(BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private static final Set<BookingStatus> EDITABLE_STATUSES =
            Set.of(BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING, BookingStatus.CONFIRMED);

    /** Everything that is not finished: what the customer sees under "Active". */
    private static final Set<BookingStatus> ACTIVE_STATUSES =
            Set.of(BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final BookingInspirationImageRepository inspirationImageRepository;
    private final BookingTimelineEventRepository timelineEventRepository;
    private final BookingAssignmentDeclineRepository assignmentDeclineRepository;

    private final BookingMapper bookingMapper;
    private final BookingEventRecorder eventRecorder;
    private final QuotationRepository quotationRepository;
    private final ReviewRepository reviewRepository;
    private final PortfolioItemRepository portfolioItemRepository;

    @Transactional
    public BookingResponse createBooking(Long customerId, BookingRequest request) {
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + customerId));

        if (request.requestType() == RequestType.INDIVIDUAL_SERVICE && request.categoryId() == null) {
            throw new IllegalArgumentException("Individual service requests must specify a category");
        }

        if (request.budgetMin() != null && request.budgetMax() != null
                && request.budgetMin().compareTo(request.budgetMax()) > 0) {
            throw new IllegalArgumentException("budgetMin cannot be greater than budgetMax");
        }

        Category category = null;
        if (request.categoryId() != null) {
            category = categoryRepository.findById(request.categoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + request.categoryId()));

            ServiceGroup expectedGroup = request.requestType() == RequestType.INDIVIDUAL_SERVICE
                    ? ServiceGroup.INDIVIDUAL_SERVICE
                    : ServiceGroup.HOME_PROJECT;
            if (category.getRoot().getServiceGroup() != expectedGroup) {
                throw new IllegalArgumentException("Selected category does not match the request type");
            }
        }

        if (category != null && (!category.isActive() || !category.getRoot().isActive())) {
            throw new IllegalArgumentException("This service is not available right now");
        }

        PortfolioItem design = null;
        if (request.portfolioItemId() != null) {
            design = portfolioItemRepository.findById(request.portfolioItemId())
                    .filter(item -> item.getStatus() == PortfolioStatus.ACTIVE)
                    .orElseThrow(() -> new ResourceNotFoundException("Design not found: " + request.portfolioItemId()));
        }

        Booking booking = Booking.builder()
                .customer(customer)
                .category(category)
                .portfolioItem(design)
                .requestType(request.requestType())
                .preferredStyle(request.preferredStyle())
                .budgetMin(request.budgetMin())
                .budgetMax(request.budgetMax())
                .preferredTimeline(request.preferredTimeline())
                .location(request.location())
                .city(CityResolver.resolve(request.city(), request.location()))
                .scheduledAt(request.scheduledAt())
                .status(BookingStatus.PENDING_ASSIGNMENT)
                .notes(request.notes())
                .urgent(Boolean.TRUE.equals(request.urgent()))
                .build();

        booking = bookingRepository.save(booking);
        final Booking savedBooking = booking;

        if (request.inspirationImageUrls() != null && !request.inspirationImageUrls().isEmpty()) {
            List<BookingInspirationImage> images = request.inspirationImageUrls().stream()
                    .peek(imageUrl -> imageUrlPolicy.requireOwnImage(imageUrl, "inspirationImageUrls"))
                    .map(imageUrl -> inspirationImageRepository.save(BookingInspirationImage.builder()
                            .booking(savedBooking)
                            .imageUrl(imageUrl)
                            .build()))
                    .toList();
            booking.setInspirationImages(images);
        }

        eventRecorder.recordSubmitted(booking);

        return toResponse(booking, customerId);
    }

    @Transactional
    public BookingResponse addInspirationImage(Long customerId, Long bookingId, String imageUrl) {
        Booking booking = findBooking(bookingId);

        if (!booking.getCustomer().getId().equals(customerId)) {
            throw bookingNotFound(bookingId);
        }
        if (!EDITABLE_STATUSES.contains(booking.getStatus())) {
            throw new InvalidStateTransitionException(
                    "Cannot add inspiration images to a booking with status " + booking.getStatus());
        }

        imageUrlPolicy.requireOwnImage(imageUrl, "imageUrl");
        inspirationImageRepository.save(BookingInspirationImage.builder()
                .booking(booking)
                .imageUrl(imageUrl)
                .build());

        return toResponse(findBooking(bookingId), customerId);
    }

    @Transactional
    @Audited(action = AuditAction.BOOKING_ASSIGNED, targetType = "BOOKING", targetIdArg = 0, summary = "Assigned professional #{1} to booking GRV-{0}")
    public BookingResponse assignProfessional(Long bookingId, Long professionalId) {
        Booking booking = findBooking(bookingId);

        if (booking.getProfessional() != null || booking.getStatus() != BookingStatus.PENDING_ASSIGNMENT) {
            throw new InvalidStateTransitionException("This booking is not awaiting professional assignment");
        }

        User professional = userRepository.findById(professionalId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found: " + professionalId));

        if (professional.getRole() != Role.PROFESSIONAL) {
            throw new IllegalArgumentException("Selected user is not a professional");
        }
        requireApproved(professional);

        booking.setProfessional(professional);
        booking.setStatus(BookingStatus.PENDING);
        booking = bookingRepository.save(booking);
        eventRecorder.recordAssigned(booking);
        return toResponse(booking, null);
    }

    /**
     * Admin only, and only while the professional has not accepted yet ({@code PENDING}): once they
     * have confirmed, the customer has been told who is coming, so swapping them is a cancellation
     * conversation, not a quiet reassignment. The status stays {@code PENDING} - the new professional
     * must accept it themselves.
     */
    @Transactional
    @Audited(action = AuditAction.BOOKING_REASSIGNED, targetType = "BOOKING", targetIdArg = 0, summary = "Reassigned booking GRV-{0} to professional #{1}")
    public BookingResponse reassignProfessional(Long bookingId, Long professionalId, String reason) {
        Booking booking = findBooking(bookingId);

        if (booking.getStatus() != BookingStatus.PENDING || booking.getProfessional() == null) {
            throw new InvalidStateTransitionException(
                    "Only a booking waiting for its professional to accept can be reassigned");
        }

        User previous = booking.getProfessional();
        if (previous.getId().equals(professionalId)) {
            throw new IllegalArgumentException("This professional is already assigned to the booking");
        }

        User professional = userRepository.findById(professionalId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found: " + professionalId));
        if (professional.getRole() != Role.PROFESSIONAL) {
            throw new IllegalArgumentException("Selected user is not a professional");
        }
        requireApproved(professional);

        booking.setProfessional(professional);
        booking = bookingRepository.save(booking);
        eventRecorder.recordReassigned(booking, previous, Text.trimToNull(reason));
        return toResponse(booking, null);
    }

    /**
     * Admin only: the professional assigned to this booking turned it down (they are not in the app flow - they were
     * told by phone). The booking goes back to awaiting assignment so it can be assigned again, and every admin gets
     * an alert with the reason. Only while the professional has not accepted ({@code PENDING}), like reassignment.
     * Nothing is shown to the customer or the professional.
     */
    @Transactional
    @Audited(action = AuditAction.ASSIGNMENT_DECLINE_RECORDED, targetType = "BOOKING", targetIdArg = 0, summary = "Recorded an assignment decline on booking GRV-{0}")
    public BookingResponse recordAssignmentDecline(Long bookingId, Long adminId, String reason) {
        Booking booking = findBooking(bookingId);
        if (booking.getStatus() != BookingStatus.PENDING || booking.getProfessional() == null) {
            throw new InvalidStateTransitionException(
                    "A decline can only be recorded for a booking waiting for its professional to accept");
        }
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + adminId));
        String cleanReason = Text.trimToNull(reason);
        if (cleanReason == null) {
            throw new IllegalArgumentException("A reason is required");
        }

        User professional = booking.getProfessional();
        assignmentDeclineRepository.save(BookingAssignmentDecline.builder()
                .booking(booking).professional(professional).recordedBy(admin).reason(cleanReason).build());
        booking.setProfessional(null);
        booking.setStatus(BookingStatus.PENDING_ASSIGNMENT);
        booking = bookingRepository.save(booking);
        eventRecorder.recordAssignmentDeclined(booking, professional, cleanReason);
        return toResponse(booking, null);
    }

    @Transactional(readOnly = true)
    public List<AssignmentDeclineResponse> getAssignmentDeclines(Long bookingId) {
        findBooking(bookingId);
        return assignmentDeclineRepository.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .map(d -> new AssignmentDeclineResponse(d.getId(), bookingId, d.getProfessional().getId(),
                        d.getProfessional().getFullName(), d.getReason(), d.getRecordedBy().getId(),
                        d.getRecordedBy().getFullName(), d.getCreatedAt()))
                .toList();
    }

    /**
     * The admin's view of every booking, narrowed by {@code filter}.
 Separate from
     * {@link #getBookingsForUser}, which answers "which bookings are mine?" - an admin is a
     * participant in none, and sees all of them.
     */
    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> getBookingsForAdmin(AdminBookingFilter filter, Pageable pageable) {
        Specification<Booking> spec = Specification
                .where(BookingSpecifications.hasStatusIn(filter.statuses()))
                .and(BookingSpecifications.hasRequestType(filter.requestType()))
                .and(BookingSpecifications.inCategory(filter.categoryId()))
                .and(BookingSpecifications.locationContains(filter.city()))
                .and(BookingSpecifications.isUrgent(filter.urgent()))
                .and(BookingSpecifications.isAssigned(filter.assigned()))
                .and(BookingSpecifications.forProfessional(filter.professionalId()))
                .and(BookingSpecifications.forCustomer(filter.customerId()))
                .and(BookingSpecifications.createdFrom(filter.createdFrom()))
                .and(BookingSpecifications.createdBefore(filter.createdBefore()))
                .and(BookingSpecifications.matchesSearch(filter.search()));

        Page<Booking> bookings = bookingRepository.findAll(spec, pageable);
        return PageResponse.from(new PageImpl<>(
                toResponses(bookings.getContent(), null), pageable, bookings.getTotalElements()));
    }

    /**
     * @param statuses     optional filter; null or empty means every status
     * @param actionNeeded customers only: keep just the active bookings whose quotation is waiting
     *                     for their answer (combined with {@code statuses} when both are given)
     */
    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> getBookingsForUser(Long userId, Role role, List<BookingStatus> statuses,
                                                            boolean actionNeeded, Pageable pageable) {
        boolean filtered = statuses != null && !statuses.isEmpty();
        Page<Booking> bookings;
        if (role == Role.PROFESSIONAL) {
            if (actionNeeded) {
                throw new IllegalArgumentException("actionNeeded is only available to customers");
            }
            bookings = filtered
                    ? bookingRepository.findByProfessionalIdAndStatusIn(userId, statuses, pageable)
                    : bookingRepository.findByProfessionalId(userId, pageable);
        } else if (actionNeeded) {
            Set<BookingStatus> active = new HashSet<>(ACTIVE_STATUSES);
            if (filtered) {
                active.retainAll(statuses);
            }
            bookings = active.isEmpty()
                    ? Page.empty(pageable)
                    : bookingRepository.findAwaitingQuotationResponse(userId, active, QuotationStatus.SENT, pageable);
        } else {
            bookings = filtered
                    ? bookingRepository.findByCustomerIdAndStatusIn(userId, statuses, pageable)
                    : bookingRepository.findByCustomerId(userId, pageable);
        }

        return PageResponse.from(new PageImpl<>(
                toResponses(bookings.getContent(), userId), pageable, bookings.getTotalElements()));
    }

    @Transactional(readOnly = true)
    public BookingCountsResponse getCounts(Long userId, Role role) {
        if (role == Role.ADMIN) {
            return getAdminCounts();
        }
        boolean professional = role == Role.PROFESSIONAL;
        List<BookingRepository.StatusCount> rows = professional
                ? bookingRepository.countByProfessionalGroupedByStatus(userId)
                : bookingRepository.countByCustomerGroupedByStatus(userId);

        Map<BookingStatus, Long> byStatus = new EnumMap<>(BookingStatus.class);
        for (BookingStatus status : BookingStatus.values()) {
            byStatus.put(status, 0L);
        }
        rows.forEach(row -> byStatus.put(row.getStatus(), row.getTotal()));

        long awaiting = professional
                ? 0
                : quotationRepository.countForCustomer(userId, QuotationStatus.SENT, ACTIVE_STATUSES);
        return new BookingCountsResponse(byStatus, awaiting);
    }

    /**
     * Only an admin-approved professional can take a booking. A professional with no profile row at all
     * (an account that predates profiles) is let through, as before.
     */
    private void requireApproved(User professional) {
        ProfessionalProfile profile = professional.getProfessionalProfile();
        if (profile != null && profile.getApprovalStatus() != ProfessionalApprovalStatus.APPROVED) {
            throw new InvalidStateTransitionException(
                    professional.getFullName() + " has not been approved and cannot be assigned bookings");
        }
    }

    /** Platform-wide totals for the admin's tab badges; {@code awaitingQuotationResponse} spans every customer. */
    private BookingCountsResponse getAdminCounts() {
        Map<BookingStatus, Long> byStatus = new EnumMap<>(BookingStatus.class);
        for (BookingStatus status : BookingStatus.values()) {
            byStatus.put(status, 0L);
        }
        bookingRepository.countAllGroupedByStatus().forEach(row -> byStatus.put(row.getStatus(), row.getTotal()));
        long awaiting = quotationRepository.countByStatusAndBooking_StatusIn(QuotationStatus.SENT, ACTIVE_STATUSES);
        return new BookingCountsResponse(byStatus, awaiting);
    }

    /**
     * The admin work queue: every booking still waiting for someone to be assigned to it.
     * Deliberately not folded into {@link #getBookingsForUser} - that one answers "which
     * bookings are mine?", scoped to the caller, and an admin is a participant in none of
     * them. This answers "which bookings need me?", which is a different question with a
     * different audience.
     */
    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> getBookingsAwaitingAssignment(Pageable pageable) {
        Page<Booking> bookings = bookingRepository.findByStatus(BookingStatus.PENDING_ASSIGNMENT, pageable);
        return PageResponse.from(new PageImpl<>(
                toResponses(bookings.getContent(), null), pageable, bookings.getTotalElements()));
    }

    @Transactional(readOnly = true)
    public BookingResponse getById(Long userId, Role role, Long bookingId) {
        Booking booking = findBooking(bookingId);
        assertParticipantOrAdmin(userId, role, booking);
        return toResponse(booking, userId);
    }

    @Transactional(readOnly = true)
    public List<BookingTimelineEventResponse> getTimeline(Long userId, Role role, Long bookingId) {
        Booking booking = findBooking(bookingId);
        assertParticipantOrAdmin(userId, role, booking);
        return timelineEventRepository.findByBookingIdOrderByCreatedAtAsc(bookingId).stream()
                .map(this::toTimelineResponse)
                .toList();
    }

    @Transactional
    public BookingResponse cancel(Long customerId, Long bookingId, String reason) {
        return cancel(customerId, bookingId, reason, null);
    }

    @Transactional
    public BookingResponse cancel(Long customerId, Long bookingId, String reason, CancellationReasonCode code) {
        bookingRepository.findWithLockById(bookingId);
        Booking booking = findBooking(bookingId);

        if (!booking.getCustomer().getId().equals(customerId)) {
            throw bookingNotFound(bookingId);
        }

        booking = cancelBooking(booking, reason, code, false);
        return toResponse(booking, customerId);
    }

    /** Velora cancelling on the customer's behalf (they phoned in, the request is unserviceable, ...). */
    @Transactional
    public BookingResponse cancelAsAdmin(Long bookingId, String reason) {
        return cancelAsAdmin(bookingId, reason, null);
    }

    @Transactional
    @Audited(action = AuditAction.BOOKING_CANCELLED, targetType = "BOOKING", targetIdArg = 0, summary = "Cancelled booking GRV-{0}")
    public BookingResponse cancelAsAdmin(Long bookingId, String reason, CancellationReasonCode code) {
        bookingRepository.findWithLockById(bookingId);
        Booking booking = cancelBooking(findBooking(bookingId), reason, code, true);
        return toResponse(booking, null);
    }

    private Booking cancelBooking(Booking booking, String reason, CancellationReasonCode code, boolean byAdmin) {
        if (code == CancellationReasonCode.UNKNOWN) {
            throw new IllegalArgumentException("UNKNOWN is not a valid cancellation reason code");
        }
        if (!CANCELLABLE_STATUSES.contains(booking.getStatus())) {
            throw new InvalidStateTransitionException(
                    "Cannot cancel a booking with status " + booking.getStatus());
        }

        BookingStatus previousStatus = booking.getStatus();
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancellationReason(Text.trimToNull(reason));
        booking.setCancellationReasonCode(code == null ? CancellationReasonCode.OTHER : code);
        booking.setCancelledBy(byAdmin ? CancelledBy.ADMIN : CancelledBy.CUSTOMER);
        booking = bookingRepository.save(booking);
        if (byAdmin) {
            eventRecorder.recordCancelledByAdmin(booking, previousStatus);
        } else {
            eventRecorder.recordCancelled(booking, previousStatus);
        }
        return booking;
    }

    @Transactional
    public BookingResponse updateStatus(Long professionalId, Long bookingId, BookingStatus newStatus) {
        bookingRepository.findWithLockById(bookingId);
        Booking booking = findBooking(bookingId);

        if (booking.getProfessional() == null || !booking.getProfessional().getId().equals(professionalId)) {
            throw bookingNotFound(bookingId);
        }

        validateTransition(booking.getStatus(), newStatus);

        BookingStatus previousStatus = booking.getStatus();
        booking.setStatus(newStatus);
        booking = bookingRepository.save(booking);
        eventRecorder.recordStatusChanged(booking, previousStatus, newStatus);
        return toResponse(booking, professionalId);
    }

    private void validateTransition(BookingStatus current, BookingStatus next) {
        boolean allowed = switch (current) {
            case PENDING -> next == BookingStatus.CONFIRMED || next == BookingStatus.CANCELLED;
            case CONFIRMED -> next == BookingStatus.COMPLETED || next == BookingStatus.CANCELLED;
            case PENDING_ASSIGNMENT, CANCELLED, COMPLETED -> false;
        };

        if (!allowed) {
            throw new InvalidStateTransitionException(
                    "Cannot transition booking from " + current + " to " + next);
        }
    }

    private void assertParticipantOrAdmin(Long userId, Role role, Booking booking) {
        if (role == Role.ADMIN) {
            return;
        }
        boolean isParticipant = booking.getCustomer().getId().equals(userId)
                || (booking.getProfessional() != null && booking.getProfessional().getId().equals(userId));
        if (!isParticipant) {
            throw bookingNotFound(booking.getId());
        }
    }

    private BookingResponse toResponse(Booking booking, Long viewerId) {
        return toResponses(List.of(booking), viewerId).get(0);
    }

    /**
     * Maps a page of bookings with their quotation and review state fetched in two queries total,
     * not two per booking. {@code viewerId} is whoever is looking (null for the admin queue): a
     * customer does not see a {@code DRAFT} quotation, so it is reported as no quotation.
     */
    private List<BookingResponse> toResponses(List<Booking> bookings, Long viewerId) {
        if (bookings.isEmpty()) {
            return List.of();
        }
        List<Long> ids = bookings.stream().map(Booking::getId).toList();
        Map<Long, Quotation> quotations = new HashMap<>();
        quotationRepository.findByBookingIdIn(ids).forEach(q -> quotations.put(q.getBooking().getId(), q));
        Set<Long> reviewed = new HashSet<>(reviewRepository.findReviewedBookingIds(ids));

        return bookings.stream().map(booking -> {
            Quotation quotation = quotations.get(booking.getId());
            boolean hidden = quotation != null
                    && quotation.getStatus() == QuotationStatus.DRAFT
                    && booking.getCustomer().getId().equals(viewerId);
            boolean visible = quotation != null && !hidden;
            boolean viewerIsProfessional = booking.getProfessional() != null
                    && booking.getProfessional().getId().equals(viewerId);
            return bookingMapper.toResponse(booking,
                    visible ? quotation.getStatus() : null,
                    visible ? quotation.getTotalAmount() : null,
                    visible ? quotation.getValidUntil() : null,
                    reviewed.contains(booking.getId()),
                    viewerIsProfessional ? null : booking.getCancellationReason());
        }).toList();
    }

    /**
     * Also what a non-participant gets: a booking you have no part in is reported as missing, with
     * the same message, so sequential ids cannot be used to discover which bookings exist.
     */
    private ResourceNotFoundException bookingNotFound(Long bookingId) {
        return new ResourceNotFoundException("Booking not found: " + bookingId);
    }

    private BookingTimelineEventResponse toTimelineResponse(BookingTimelineEvent event) {
        return new BookingTimelineEventResponse(
                event.getId(),
                event.getEventType(),
                event.getFromStatus(),
                event.getToStatus(),
                event.getNote(),
                event.getCreatedAt()
        );
    }

    private Booking findBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> bookingNotFound(bookingId));
    }
}
