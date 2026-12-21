package com.velora.backend.service.quotation;

import com.velora.backend.service.booking.BookingEventRecorder;

import com.velora.backend.dto.quotation.QuotationLineItemRequest;
import com.velora.backend.dto.quotation.QuotationResponse;
import com.velora.backend.dto.quotation.SaveQuotationRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationLineItem;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.quotation.QuotationMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.util.PageResponse;
import com.velora.backend.util.Text;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class QuotationService {

    private final QuotationRepository quotationRepository;
    private final BookingRepository bookingRepository;
    private final QuotationMapper quotationMapper;
    private final BookingEventRecorder eventRecorder;
    private final com.velora.backend.repository.quotation.QuotationEventRepository eventRepository;
    private final com.velora.backend.repository.user.UserRepository userRepository;
    private final QuotationPdfService pdfService;
    private final com.velora.backend.service.commercial.CommercialSettingsService settingsService;

    @Transactional
    public QuotationResponse accept(Long customerId, Long bookingId) {
        return respond(customerId, bookingId, QuotationStatus.ACCEPTED, null);
    }

    /** @param reason optional; why the customer is declining */
    @Transactional
    public QuotationResponse reject(Long customerId, Long bookingId, String reason) {
        return respond(customerId, bookingId, QuotationStatus.REJECTED, reason);
    }

    /**
     * A customer never sees a {@code DRAFT}: the professional is still working on it and has not
     * offered it yet. Professionals see their own drafts.
     */
    @Transactional(readOnly = true)
    public PageResponse<QuotationResponse> getQuotationsForUser(Long userId, Role role, Pageable pageable) {
        Page<Quotation> quotations = role == Role.PROFESSIONAL
                ? quotationRepository.findByBooking_ProfessionalId(userId, pageable)
                : quotationRepository.findByBooking_CustomerIdAndStatusNot(userId, QuotationStatus.DRAFT, pageable);

        return PageResponse.from(quotations.map(quotationMapper::toResponse));
    }

    /** The admin sees every quotation on every booking, drafts included - they are staff, not a party to the deal. */
    @Transactional(readOnly = true)
    public QuotationResponse getAsAdmin(Long bookingId) {
        return quotationMapper.toResponse(findQuotationByBooking(bookingId));
    }

    /**
     * Not read-only: the first time the customer opens a quotation that has been offered to them, that is
     * recorded ({@code viewedAt}) so an admin chasing it can tell "never opened" from "opened, no answer".
     */
    @Transactional
    public QuotationResponse get(Long userId, Long bookingId) {
        Quotation quotation = findQuotationByBooking(bookingId);
        if (!isParticipant(userId, quotation.getBooking())) {
            throw quotationNotFound(bookingId);
        }
        boolean viewerIsCustomer = quotation.getBooking().getCustomer().getId().equals(userId);
        if (quotation.getStatus() == QuotationStatus.DRAFT && viewerIsCustomer) {
            // Same error as "no quotation yet", so a customer cannot tell a draft exists.
            throw quotationNotFound(bookingId);
        }
        if (viewerIsCustomer && quotation.getViewedAt() == null) {
            quotation.setViewedAt(Instant.now());
            quotationRepository.save(quotation);
        }
        return quotationMapper.toResponse(quotation);
    }

    /** The customer's own copy: only once it has been sent to them, and only for the request's customer. */
    @Transactional(readOnly = true)
    public byte[] pdfForCustomer(Long customerId, Long bookingId) {
        Quotation quotation = findQuotationByBooking(bookingId);
        if (!quotation.getBooking().getCustomer().getId().equals(customerId) || quotation.getStatus() == QuotationStatus.DRAFT) {
            throw quotationNotFound(bookingId);
        }
        return pdfService.render(quotation, settingsService.load());
    }

    private QuotationResponse respond(Long customerId, Long bookingId, QuotationStatus newStatus, String reason) {
        lockBooking(bookingId);
        Quotation quotation = findQuotationByBooking(bookingId);

        if (!quotation.getBooking().getCustomer().getId().equals(customerId)) {
            throw quotationNotFound(bookingId);
        }
        if (quotation.getStatus() != QuotationStatus.SENT) {
            throw new InvalidStateTransitionException("Only a sent quotation can be accepted or rejected");
        }
        if (quotation.getBooking().getStatus() == BookingStatus.CANCELLED) {
            throw new InvalidStateTransitionException("This request was cancelled, so its quotation can no longer be answered");
        }

        quotation.setStatus(newStatus);
        if (newStatus == QuotationStatus.REJECTED) {
            quotation.setRejectionReason(Text.trimToNull(reason));
        }
        QuotationResponse response = quotationMapper.toResponse(quotationRepository.save(quotation));
        eventRepository.save(com.velora.backend.entity.quotation.QuotationEvent.builder().quotation(quotation)
                .revisionNumber(quotation.getRevision())
                .eventType(newStatus == QuotationStatus.ACCEPTED ? com.velora.backend.entity.quotation.QuotationEventType.ACCEPTED
                        : com.velora.backend.entity.quotation.QuotationEventType.REJECTED)
                .actor(userRepository.getReferenceById(customerId)).note(newStatus == QuotationStatus.REJECTED ? Text.trimToNull(reason) : null).build());
        if (newStatus == QuotationStatus.ACCEPTED) {
            eventRecorder.recordQuotationAccepted(quotation.getBooking());
        } else if (newStatus == QuotationStatus.REJECTED) {
            eventRecorder.recordQuotationRejected(quotation.getBooking());
        }
        return response;
    }

    /** Serialises state changes on one booking and its quotation (see BookingRepository.findWithLockById). */
    private void lockBooking(Long bookingId) {
        bookingRepository.findWithLockById(bookingId);
    }

    private boolean isAssignedProfessional(Long professionalId, Booking booking) {
        return booking.getProfessional() != null && booking.getProfessional().getId().equals(professionalId);
    }

    private boolean isParticipant(Long userId, Booking booking) {
        return booking.getCustomer().getId().equals(userId) || isAssignedProfessional(userId, booking);
    }

    /*
     * Non-participants get the same "not found" their request would get if the booking or
     * quotation did not exist, using the message of the lookup that endpoint performs first, so
     * sequential ids cannot be used to discover which bookings exist.
     */
    private ResourceNotFoundException bookingNotFound(Long bookingId) {
        return new ResourceNotFoundException("Booking not found: " + bookingId);
    }

    private Booking findBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> bookingNotFound(bookingId));
    }

    private Quotation findQuotationByBooking(Long bookingId) {
        return quotationRepository.findByBookingId(bookingId)
                .orElseThrow(() -> quotationNotFound(bookingId));
    }

    private ResourceNotFoundException quotationNotFound(Long bookingId) {
        return new ResourceNotFoundException("No quotation found for booking: " + bookingId);
    }
}
