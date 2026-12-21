package com.velora.backend.service.estimate;

import com.velora.backend.aspect.Audited;
import com.velora.backend.dto.estimate.EstimateInputResponse;
import com.velora.backend.dto.estimate.EstimateItemRequest;
import com.velora.backend.dto.estimate.EstimateMediaRequest;
import com.velora.backend.dto.estimate.SaveEstimateInputRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.estimate.EstimateInput;
import com.velora.backend.entity.estimate.EstimateInputItem;
import com.velora.backend.entity.estimate.EstimateInputMedia;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.sitevisit.SiteVisit;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.estimate.EstimateInputMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.estimate.EstimateInputRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.sitevisit.SiteVisitRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.media.ImageUrlPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Technical estimate inputs. Who may give one: a technical team member ({@link Permission#PROVIDE_ESTIMATE_INPUT}),
 * or a supervisor ({@link Permission#SUPERVISE_PROJECTS}) who is the assigned visitor on one of this request's site
 * visits. Only the author changes an input. An input never becomes a quotation by itself: the Admin reads them and
 * writes the commercial quotation.
 */
@Service
@RequiredArgsConstructor
public class EstimateInputService {

    private final EstimateInputRepository repository;
    private final BookingRepository bookingRepository;
    private final SiteVisitRepository siteVisitRepository;
    private final QuotationRepository quotationRepository;
    private final UserRepository userRepository;
    private final EstimateInputMapper mapper;
    private final ImageUrlPolicy imageUrlPolicy;

    @Transactional(readOnly = true)
    public List<EstimateInputResponse> list(UserPrincipal actor, Long bookingId) {
        boolean sees = actor.hasPermission(Permission.PREPARE_QUOTATIONS) || actor.hasPermission(Permission.APPROVE_COMMERCIAL_EXCEPTIONS);
        if (!sees && !mayProvide(actor, bookingId)) {
            throw new UnauthorizedActionException("You are not allowed to see estimate inputs for this request");
        }
        return repository.findByBookingIdOrderByCreatedAtAsc(bookingId).stream()
                .filter(i -> sees || i.getSubmittedBy().getId().equals(actor.getId()))
                .map(mapper::toResponse).toList();
    }

    @Transactional
    @Audited(action = AuditAction.ESTIMATE_INPUT_SUBMITTED, targetType = "BOOKING", targetIdArg = 1,
            summary = "Submitted an estimate input for request #{1}")
    public EstimateInputResponse create(UserPrincipal actor, Long bookingId, SaveEstimateInputRequest request) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        requireMayProvide(actor, bookingId);
        requireOpen(booking);
        EstimateInput input = EstimateInput.builder().booking(booking)
                .submittedBy(userRepository.getReferenceById(actor.getId())).build();
        apply(input, bookingId, request);
        return mapper.toResponse(repository.save(input));
    }

    @Transactional
    public EstimateInputResponse update(UserPrincipal actor, Long id, SaveEstimateInputRequest request) {
        EstimateInput input = loadOwn(actor, id);
        requireOpen(input.getBooking());
        apply(input, input.getBooking().getId(), request);
        return mapper.toResponse(input);
    }

    @Transactional
    public void delete(UserPrincipal actor, Long id) {
        EstimateInput input = loadOwn(actor, id);
        requireOpen(input.getBooking());
        repository.delete(input);
    }

    @Transactional
    public EstimateInputResponse addMedia(UserPrincipal actor, Long id, EstimateMediaRequest request) {
        EstimateInput input = loadOwn(actor, id);
        requireOpen(input.getBooking());
        imageUrlPolicy.requireOwnImage(request.url(), "url");
        input.getMedia().add(EstimateInputMedia.builder().estimateInput(input).url(request.url().trim())
                .caption(blankToNull(request.caption())).uploadedBy(userRepository.getReferenceById(actor.getId())).build());
        repository.flush();
        return mapper.toResponse(input);
    }

    @Transactional
    public EstimateInputResponse removeMedia(UserPrincipal actor, Long id, Long mediaId) {
        EstimateInput input = loadOwn(actor, id);
        requireOpen(input.getBooking());
        if (!input.getMedia().removeIf(m -> m.getId().equals(mediaId))) {
            throw new ResourceNotFoundException("Photo not found");
        }
        return mapper.toResponse(input);
    }

    // ------------------------------------------------------------------------------------------

    private void apply(EstimateInput input, Long bookingId, SaveEstimateInputRequest request) {
        if (request.siteVisitId() != null) {
            SiteVisit visit = siteVisitRepository.findById(request.siteVisitId())
                    .orElseThrow(() -> new ResourceNotFoundException("Site visit not found"));
            if (!visit.getBooking().getId().equals(bookingId)) {
                throw new IllegalArgumentException("That site visit belongs to a different request");
            }
            input.setSiteVisit(visit);
        } else {
            input.setSiteVisit(null);
        }
        input.setTechnicalNotes(blankToNull(request.technicalNotes()));
        input.getItems().clear();
        int order = 0;
        for (EstimateItemRequest r : request.items()) {
            requireAmountMatches(r, order + 1);
            input.getItems().add(EstimateInputItem.builder().estimateInput(input).kind(r.kind())
                    .description(r.description().trim()).quantity(r.quantity()).unit(blankToNull(r.unit()))
                    .unitCost(r.unitCost()).amount(r.amount().setScale(2, RoundingMode.HALF_UP)).sortOrder(order++).build());
        }
    }

    private static void requireAmountMatches(EstimateItemRequest item, int line) {
        if (item.quantity() == null || item.unitCost() == null) {
            return;
        }
        BigDecimal expected = item.quantity().multiply(item.unitCost()).setScale(2, RoundingMode.HALF_UP);
        if (item.amount().setScale(2, RoundingMode.HALF_UP).compareTo(expected) != 0) {
            throw new IllegalArgumentException("Line " + line + ": amount must equal quantity x unit cost (" + expected + ")");
        }
    }

    private EstimateInput loadOwn(UserPrincipal actor, Long id) {
        EstimateInput input = repository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Estimate input not found"));
        if (!input.getSubmittedBy().getId().equals(actor.getId())) {
            throw new UnauthorizedActionException("Only the person who submitted an estimate input can change it");
        }
        requireMayProvide(actor, input.getBooking().getId());
        return input;
    }

    private void requireMayProvide(UserPrincipal actor, Long bookingId) {
        if (!mayProvide(actor, bookingId)) {
            throw new UnauthorizedActionException("You are not allowed to provide estimate inputs for this request");
        }
    }

    private boolean mayProvide(UserPrincipal actor, Long bookingId) {
        if (!actor.isInternal()) {
            return false;
        }
        if (actor.hasPermission(Permission.PROVIDE_ESTIMATE_INPUT)) {
            return true;
        }
        return actor.hasPermission(Permission.SUPERVISE_PROJECTS)
                && siteVisitRepository.findByBookingIdOrderByScheduledAtDesc(bookingId).stream()
                .anyMatch(v -> v.getVisitor().getId().equals(actor.getId()));
    }

    private void requireOpen(Booking booking) {
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.COMPLETED) {
            throw new InvalidStateTransitionException("This request is closed");
        }
        quotationRepository.findByBookingId(booking.getId()).ifPresent(q -> {
            if (q.getStatus() == QuotationStatus.ACCEPTED) {
                throw new InvalidStateTransitionException("The quotation was accepted, so estimate inputs are locked");
            }
        });
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
