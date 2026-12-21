package com.velora.backend.service.commercial;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.velora.backend.dto.estimate.EstimateInputResponse;
import com.velora.backend.dto.quotation.CommercialQuotationResponse;
import com.velora.backend.dto.quotation.CostLineRequest;
import com.velora.backend.dto.quotation.PendingApprovalResponse;
import com.velora.backend.dto.quotation.QuotationHistoryResponse;
import com.velora.backend.dto.quotation.QuotationLineItemRequest;
import com.velora.backend.dto.quotation.QuotationWorkspaceResponse;
import com.velora.backend.dto.quotation.SaveCommercialQuotationRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.commercial.CommercialSettings;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.quotation.ApprovalStatus;
import com.velora.backend.entity.quotation.LineKind;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationCostLine;
import com.velora.backend.entity.quotation.QuotationEvent;
import com.velora.backend.entity.quotation.QuotationEventType;
import com.velora.backend.entity.quotation.QuotationLineItem;
import com.velora.backend.entity.quotation.QuotationRevision;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.sitevisit.SiteVisitStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.commercial.CommercialQuotationMapper;
import com.velora.backend.mapper.estimate.EstimateInputMapper;
import com.velora.backend.mapper.sitevisit.SiteVisitMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.estimate.EstimateInputRepository;
import com.velora.backend.repository.quotation.QuotationEventRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.quotation.QuotationRevisionRepository;
import com.velora.backend.repository.sitevisit.SiteVisitRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.booking.BookingEventRecorder;
import com.velora.backend.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Admin-owned quotations. Admin (PREPARE_QUOTATIONS) builds the internal costing and the customer-facing lines;
 * technical staff only supply estimate inputs; a Director (APPROVE_COMMERCIAL_EXCEPTIONS) decides exceptions.
 * <p>
 * Lifecycle (separate from the booking's status): DRAFT -> [approval] -> SENT -> ACCEPTED | REJECTED, where
 * REJECTED (or a withdrawn SENT) can be reopened as a new revision. An ACCEPTED quotation is never changed here;
 * a change after acceptance belongs to the change-order process.
 * <p>
 * Enforced on the server, whatever any screen shows: no send without a reconciled price, no send while a needed
 * approval is missing, any edit voids a previous approval, and the preparer cannot approve their own exception
 * unless the business has explicitly allowed it.
 */
@Service
@RequiredArgsConstructor
public class CommercialQuotationService {

    private final QuotationRepository quotationRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final SiteVisitRepository siteVisitRepository;
    private final EstimateInputRepository estimateInputRepository;
    private final QuotationEventRepository eventRepository;
    private final QuotationRevisionRepository revisionRepository;
    private final CommercialSettingsService settingsService;
    private final CommercialQuotationMapper mapper;
    private final EstimateInputMapper estimateMapper;
    private final SiteVisitMapper siteVisitMapper;
    private final BookingEventRecorder eventRecorder;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;
    private final com.velora.backend.service.quotation.QuotationPdfService pdfService;

    // ------------------------------------------------------------------ reading

    @Transactional
    public QuotationWorkspaceResponse workspace(UserPrincipal actor, Long bookingId) {
        requireViewer(actor);
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        CommercialSettings settings = settingsService.load();
        var visits = siteVisitRepository.findByBookingIdOrderByScheduledAtDesc(bookingId);
        List<EstimateInputResponse> inputs = estimateInputRepository.findByBookingIdOrderByCreatedAtAsc(bookingId)
                .stream().map(estimateMapper::toResponse).toList();
        CommercialQuotationResponse quotation = quotationRepository.findByBookingId(bookingId)
                .map(q -> mapper.toResponse(q, settings)).orElse(null);
        return new QuotationWorkspaceResponse(bookingId, booking.getCustomer().getFullName(), booking.getCustomer().getPhone(),
                booking.getCategory() == null ? null : booking.getCategory().getName(), booking.getLocation(),
                booking.getNotes(), booking.getStatus(),
                visits.stream().map(siteVisitMapper::toListItem).toList(),
                visits.stream().anyMatch(v -> v.getStatus() == SiteVisitStatus.COMPLETED),
                inputs, quotation, CommercialSettingsService.unconfigured(settings));
    }

    @Transactional(readOnly = true)
    public CommercialQuotationResponse get(UserPrincipal actor, Long quotationId) {
        requireViewer(actor);
        return mapper.toResponse(load(quotationId), settingsService.load());
    }

    @Transactional(readOnly = true)
    public List<PendingApprovalResponse> pendingApprovals(UserPrincipal actor) {
        require(actor, Permission.APPROVE_COMMERCIAL_EXCEPTIONS);
        return quotationRepository.findByApprovalStatusOrderByApprovalRequestedAtAsc(ApprovalStatus.PENDING).stream()
                .map(q -> new PendingApprovalResponse(q.getId(), q.getBooking().getId(), CommercialQuotationMapper.number(q.getId()),
                        q.getBooking().getCustomer().getFullName(),
                        q.getBooking().getCategory() == null ? null : q.getBooking().getCategory().getName(),
                        q.getTotalAmount(), q.getDiscountPercent(), effectiveMargin(q),
                        q.getApprovalReasons() == null ? List.<String>of() : List.of(q.getApprovalReasons().split("\n")),
                        q.getApprovalRequestedBy() == null ? null : q.getApprovalRequestedBy().getFullName(),
                        q.getApprovalRequestedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public QuotationHistoryResponse history(UserPrincipal actor, Long quotationId) {
        requireViewer(actor);
        load(quotationId);
        return new QuotationHistoryResponse(
                eventRepository.findByQuotationIdOrderByCreatedAtAscIdAsc(quotationId).stream()
                        .map(e -> new QuotationHistoryResponse.Event(e.getId(), e.getRevisionNumber(), e.getEventType(),
                                e.getActor() == null ? null : e.getActor().getId(),
                                e.getActor() == null ? null : e.getActor().getFullName(), e.getNote(), e.getCreatedAt()))
                        .toList(),
                revisionRepository.findByQuotationIdOrderByRevisionNumberAsc(quotationId).stream()
                        .map(r -> new QuotationHistoryResponse.Revision(r.getRevisionNumber(),
                                r.getCreatedBy() == null ? null : r.getCreatedBy().getId(),
                                r.getCreatedBy() == null ? null : r.getCreatedBy().getFullName(), r.getCreatedAt()))
                        .toList());
    }

    @Transactional(readOnly = true)
    public JsonNode revision(UserPrincipal actor, Long quotationId, int revisionNumber) {
        requireViewer(actor);
        QuotationRevision r = revisionRepository.findByQuotationIdAndRevisionNumber(quotationId, revisionNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Revision not found"));
        try {
            return objectMapper.readTree(r.getSnapshot());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored revision could not be read", e);
        }
    }

    /** The customer-facing document for staff, drafts included (watermarked). */
    @Transactional(readOnly = true)
    public byte[] pdf(UserPrincipal actor, Long quotationId) {
        requireViewer(actor);
        return pdfService.render(load(quotationId), settingsService.load());
    }

    // ------------------------------------------------------------------ authoring

    @Transactional
    public CommercialQuotationResponse saveDraft(UserPrincipal actor, Long bookingId, SaveCommercialQuotationRequest request) {
        require(actor, Permission.PREPARE_QUOTATIONS);
        bookingRepository.findWithLockById(bookingId);
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.COMPLETED) {
            throw new InvalidStateTransitionException("A quotation cannot be prepared for a closed request");
        }
        User user = userRepository.getReferenceById(actor.getId());
        Quotation q = quotationRepository.findByBookingId(bookingId).orElse(null);
        boolean created = q == null;
        if (created) {
            q = Quotation.builder().booking(booking).status(QuotationStatus.DRAFT).totalAmount(BigDecimal.ZERO)
                    .preparedBy(user).build();
        } else if (q.getStatus() != QuotationStatus.DRAFT) {
            throw new InvalidStateTransitionException(q.getStatus() == QuotationStatus.ACCEPTED
                    ? "An accepted quotation cannot be edited. A change after acceptance goes through a change order"
                    : "Reopen the quotation as a new revision before editing it");
        }

        q.setNotes(blankToNull(request.notes()));
        q.setValidUntil(request.validUntil());
        q.setPaymentTerms(blankToNull(request.paymentTerms()));
        q.setSpecialTerms(blankToNull(request.specialTerms()));
        q.setMarginPercent(request.marginPercent());
        q.setDiscountPercent(request.discountPercent() == null ? BigDecimal.ZERO : request.discountPercent());
        replaceCostLines(q, request.costLines());
        BigDecimal cost = q.getCostLines().stream().map(QuotationCostLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        QuotationPricing.Result pricing = cost.signum() > 0 && q.getMarginPercent() == null
                ? new QuotationPricing.Result(QuotationPricing.money(cost), QuotationPricing.money(BigDecimal.ZERO),
                QuotationPricing.money(BigDecimal.ZERO), QuotationPricing.money(BigDecimal.ZERO), null)
                : QuotationPricing.calculate(cost, q.getMarginPercent(), q.getDiscountPercent());
        q.setCostTotal(pricing.costTotal());
        q.setListPrice(pricing.listPrice());
        q.setDiscountAmount(pricing.discountAmount());
        q.setTotalAmount(pricing.finalAmount());
        replaceLineItems(q, request.lineItems(), pricing, q.getDiscountPercent());

        // Any edit voids an earlier approval: an approval is only ever for the exact content that was submitted.
        boolean voided = q.getApprovalStatus() == ApprovalStatus.PENDING || q.getApprovalStatus() == ApprovalStatus.APPROVED;
        q.setApprovalStatus(ApprovalStatus.NONE);
        q.setApprovalReasons(null);
        q.setApprovalComment(null);
        q.setApprovalDecidedBy(null);
        q.setApprovalDecidedAt(null);
        q.setApprovalRequestedBy(null);
        q.setApprovalRequestedAt(null);
        q.setLastEditedBy(user);

        q = quotationRepository.save(q);
        record(q, created ? QuotationEventType.CREATED : QuotationEventType.EDITED, user,
                voided ? "Approval status was cleared by this edit" : null);
        auditLogService.record(created ? AuditAction.QUOTATION_CREATED : AuditAction.QUOTATION_EDITED, "QUOTATION", q.getId(),
                (created ? "Created quotation #" : "Edited quotation #") + q.getId());
        return mapper.toResponse(q, settingsService.load());
    }

    @Transactional
    public CommercialQuotationResponse submitForApproval(UserPrincipal actor, Long quotationId) {
        require(actor, Permission.PREPARE_QUOTATIONS);
        Quotation q = loadLocked(quotationId);
        requireDraft(q);
        requireComplete(q);
        CommercialSettings settings = settingsService.load();
        List<String> reasons = reasonsFor(q, settings);
        User user = userRepository.getReferenceById(actor.getId());
        if (reasons.isEmpty()) {
            q.setApprovalStatus(ApprovalStatus.NOT_REQUIRED);
            q.setApprovalReasons(null);
            record(q, QuotationEventType.APPROVAL_NOT_REQUIRED, user, "No approval rule applies");
            return mapper.toResponse(q, settings);
        }
        q.setApprovalStatus(ApprovalStatus.PENDING);
        q.setApprovalReasons(String.join("\n", reasons));
        q.setApprovalRequestedBy(user);
        q.setApprovalRequestedAt(Instant.now());
        q.setApprovalDecidedBy(null);
        q.setApprovalDecidedAt(null);
        q.setApprovalComment(null);
        record(q, QuotationEventType.APPROVAL_REQUESTED, user, String.join("; ", reasons));
        auditLogService.record(AuditAction.QUOTATION_APPROVAL_REQUESTED, "QUOTATION", q.getId(),
                "Requested approval for quotation #" + q.getId());
        notifyApprovers(q, actor, settings);
        return mapper.toResponse(q, settings);
    }

    @Transactional
    public CommercialQuotationResponse decide(UserPrincipal actor, Long quotationId, boolean approve, String comment) {
        require(actor, Permission.APPROVE_COMMERCIAL_EXCEPTIONS);
        Quotation q = loadLocked(quotationId);
        requireDraft(q);
        if (q.getApprovalStatus() != ApprovalStatus.PENDING) {
            throw new InvalidStateTransitionException("This quotation is not waiting for an approval decision");
        }
        CommercialSettings settings = settingsService.load();
        if (involves(q, actor.getId()) && !Boolean.TRUE.equals(settings.getSelfApprovalAllowed())) {
            throw new UnauthorizedActionException(
                    "You prepared or submitted this quotation, so another approver must decide its exception");
        }
        if (!approve && (comment == null || comment.isBlank())) {
            throw new IllegalArgumentException("Give a reason when rejecting");
        }
        User user = userRepository.getReferenceById(actor.getId());
        q.setApprovalStatus(approve ? ApprovalStatus.APPROVED : ApprovalStatus.REJECTED);
        q.setApprovalDecidedBy(user);
        q.setApprovalDecidedAt(Instant.now());
        q.setApprovalComment(blankToNull(comment));
        record(q, approve ? QuotationEventType.APPROVED : QuotationEventType.APPROVAL_REJECTED, user, blankToNull(comment));
        auditLogService.record(AuditAction.QUOTATION_APPROVAL_DECIDED, "QUOTATION", q.getId(),
                (approve ? "Approved" : "Rejected") + " the exception on quotation #" + q.getId());
        if (q.getApprovalRequestedBy() != null) {
            notificationService.create(q.getApprovalRequestedBy(), NotificationType.QUOTATION_APPROVAL_DECIDED,
                    approve ? "Quotation approved" : "Quotation not approved",
                    "Quotation " + CommercialQuotationMapper.number(q.getId()) + (approve
                            ? " was approved. You can send it." : " was not approved: " + blankToNull(comment)),
                    q.getBooking().getId());
        }
        return mapper.toResponse(q, settings);
    }

    @Transactional
    public CommercialQuotationResponse send(UserPrincipal actor, Long quotationId) {
        require(actor, Permission.PREPARE_QUOTATIONS);
        Quotation q = loadLocked(quotationId);
        requireDraft(q);
        requireComplete(q);
        Booking booking = q.getBooking();
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.COMPLETED) {
            throw new InvalidStateTransitionException("This request is closed");
        }
        CommercialSettings settings = settingsService.load();
        List<String> reasons = reasonsFor(q, settings);
        ApprovalStatus approval = q.getApprovalStatus();
        boolean cleared = approval == ApprovalStatus.APPROVED
                || (reasons.isEmpty() && (approval == ApprovalStatus.NOT_REQUIRED || approval == ApprovalStatus.NONE));
        if (!cleared) {
            throw new InvalidStateTransitionException(switch (approval) {
                case PENDING -> "Waiting for the Director's approval before this can be sent";
                case REJECTED -> "The Director did not approve this quotation. Edit it and submit again";
                default -> "This quotation needs the Director's approval before it can be sent: " + String.join("; ", reasons);
            });
        }
        if (approval != ApprovalStatus.APPROVED) {
            q.setApprovalStatus(ApprovalStatus.NOT_REQUIRED);
        }
        if (q.getPaymentTerms() == null && settings.getStandardPaymentTerms() != null && !settings.getStandardPaymentTerms().isBlank()) {
            q.setPaymentTerms(settings.getStandardPaymentTerms().trim());
        }
        User user = userRepository.getReferenceById(actor.getId());
        q.setStatus(QuotationStatus.SENT);
        q.setSentAt(Instant.now());
        q.setSentBy(user);

        CommercialQuotationResponse frozen = mapper.toResponse(q, settings);
        try {
            revisionRepository.save(QuotationRevision.builder().quotation(q).revisionNumber(q.getRevision())
                    .snapshot(objectMapper.writeValueAsString(frozen)).createdBy(user).build());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not store the quotation revision", e);
        }
        record(q, QuotationEventType.SENT, user, "Revision " + q.getRevision());
        auditLogService.record(AuditAction.QUOTATION_SENT, "QUOTATION", q.getId(), "Sent quotation #" + q.getId() + " to the customer");
        eventRecorder.recordQuotationSent(booking);
        return frozen;
    }

    /** Reopens a SENT (withdraws it) or REJECTED quotation as a new revision. The sent revision stays frozen. */
    @Transactional
    public CommercialQuotationResponse revise(UserPrincipal actor, Long quotationId, String reason) {
        require(actor, Permission.PREPARE_QUOTATIONS);
        Quotation q = loadLocked(quotationId);
        if (q.getStatus() == QuotationStatus.ACCEPTED) {
            throw new InvalidStateTransitionException(
                    "An accepted quotation cannot be revised. A change after acceptance goes through a change order");
        }
        if (q.getStatus() == QuotationStatus.DRAFT) {
            throw new InvalidStateTransitionException("This quotation is already a draft");
        }
        User user = userRepository.getReferenceById(actor.getId());
        QuotationStatus was = q.getStatus();
        q.setRevision(q.getRevision() + 1);
        q.setStatus(QuotationStatus.DRAFT);
        q.setApprovalStatus(ApprovalStatus.NONE);
        q.setApprovalReasons(null);
        q.setApprovalComment(null);
        q.setApprovalDecidedBy(null);
        q.setApprovalDecidedAt(null);
        q.setApprovalRequestedBy(null);
        q.setApprovalRequestedAt(null);
        q.setViewedAt(null);
        q.setRejectionReason(null);
        q.setLastEditedBy(user);
        record(q, QuotationEventType.REVISED, user, (was == QuotationStatus.SENT ? "Withdrawn from the customer. " : "")
                + (blankToNull(reason) == null ? "" : blankToNull(reason)));
        auditLogService.record(AuditAction.QUOTATION_REVISED, "QUOTATION", q.getId(), "Reopened quotation #" + q.getId() + " as revision " + q.getRevision());
        return mapper.toResponse(q, settingsService.load());
    }

    // ------------------------------------------------------------------ helpers

    private List<String> reasonsFor(Quotation q, CommercialSettings settings) {
        QuotationPricing.Result pricing = new QuotationPricing.Result(q.getCostTotal(), q.getListPrice(), q.getDiscountAmount(),
                q.getTotalAmount(), effectiveMargin(q));
        return CommercialApprovalPolicy.reasonsForApproval(pricing, q.getDiscountPercent(), q.getPaymentTerms(),
                q.getSpecialTerms(), settings);
    }

    private static BigDecimal effectiveMargin(Quotation q) {
        if (q.getTotalAmount().signum() == 0 || q.getCostTotal().signum() == 0) {
            return null;
        }
        return q.getTotalAmount().subtract(q.getCostTotal()).multiply(BigDecimal.valueOf(100))
                .divide(q.getTotalAmount(), 2, RoundingMode.HALF_UP);
    }

    /** The quotation must be complete and internally consistent before it can be approved or sent. */
    private void requireComplete(Quotation q) {
        if (q.getCostLines().isEmpty() || q.getCostTotal().signum() <= 0) {
            throw new IllegalArgumentException("Add the internal cost lines first");
        }
        if (q.getMarginPercent() == null) {
            throw new IllegalArgumentException("Enter the company margin");
        }
        List<QuotationLineItem> items = q.getLineItems().stream().filter(l -> l.getKind() == LineKind.ITEM).toList();
        if (items.isEmpty()) {
            throw new IllegalArgumentException("Add at least one customer line item");
        }
        BigDecimal sum = items.stream().map(QuotationLineItem::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(q.getListPrice()) != 0) {
            throw new IllegalArgumentException("The customer line items add up to " + sum + " but the price before discount is "
                    + q.getListPrice() + ". They must match");
        }
    }

    private void replaceCostLines(Quotation q, List<CostLineRequest> lines) {
        q.getCostLines().clear();
        int order = 0;
        for (CostLineRequest r : lines) {
            requireProduct(r.quantity(), r.unitCost(), r.amount(), order + 1, "cost line", "unit cost");
            q.getCostLines().add(QuotationCostLine.builder().quotation(q).category(r.category()).description(r.description().trim())
                    .quantity(r.quantity()).unit(blankToNull(r.unit())).unitCost(r.unitCost())
                    .amount(r.amount().setScale(2, RoundingMode.HALF_UP)).sourceEstimateItemId(r.sourceEstimateItemId())
                    .sortOrder(order++).build());
        }
    }

    private void replaceLineItems(Quotation q, List<QuotationLineItemRequest> items, QuotationPricing.Result pricing,
                                  BigDecimal discountPercent) {
        q.getLineItems().clear();
        int order = 0;
        for (QuotationLineItemRequest r : items) {
            requireProduct(r.quantity(), r.unitPrice(), r.amount(), order + 1, "line", "unit price");
            q.getLineItems().add(QuotationLineItem.builder().quotation(q).description(r.description().trim())
                    .quantity(r.quantity()).unit(blankToNull(r.unit())).unitPrice(r.unitPrice())
                    .amount(r.amount().setScale(2, RoundingMode.HALF_UP)).sortOrder(order++).kind(LineKind.ITEM).build());
        }
        if (pricing.discountAmount().signum() > 0) {
            q.getLineItems().add(QuotationLineItem.builder().quotation(q)
                    .description("Discount (" + discountPercent.stripTrailingZeros().toPlainString() + "%)")
                    .amount(pricing.discountAmount().negate()).sortOrder(order).kind(LineKind.DISCOUNT).build());
        }
    }

    private static void requireProduct(BigDecimal quantity, BigDecimal unit, BigDecimal amount, int line, String what, String unitName) {
        if (quantity == null || unit == null) {
            return;
        }
        BigDecimal expected = quantity.multiply(unit).setScale(2, RoundingMode.HALF_UP);
        if (amount.setScale(2, RoundingMode.HALF_UP).compareTo(expected) != 0) {
            throw new IllegalArgumentException("The " + what + " " + line + ": amount must equal quantity x " + unitName + " (" + expected + ")");
        }
    }

    private boolean involves(Quotation q, Long userId) {
        return Objects.equals(idOf(q.getPreparedBy()), userId) || Objects.equals(idOf(q.getLastEditedBy()), userId)
                || Objects.equals(idOf(q.getApprovalRequestedBy()), userId);
    }

    private static Long idOf(User u) {
        return u == null ? null : u.getId();
    }

    private void notifyApprovers(Quotation q, UserPrincipal requester, CommercialSettings settings) {
        boolean selfOk = Boolean.TRUE.equals(settings.getSelfApprovalAllowed());
        for (User u : userRepository.findByRoleIn(List.of(Role.STAFF), Pageable.unpaged())) {
            Hibernate.initialize(u.getPermissions());
            if (!UserPrincipal.fromEntity(u).hasPermission(Permission.APPROVE_COMMERCIAL_EXCEPTIONS)
                    || u.getAccountStatus() == com.velora.backend.entity.user.AccountStatus.SUSPENDED
                    || (!selfOk && u.getId().equals(requester.getId()))) {
                continue;
            }
            notificationService.create(u, NotificationType.QUOTATION_APPROVAL_REQUESTED, "Quotation needs your approval",
                    "Quotation " + CommercialQuotationMapper.number(q.getId()) + " needs a decision: "
                            + String.join("; ", List.of(q.getApprovalReasons().split("\n"))),
                    q.getBooking().getId());
        }
    }

    private void record(Quotation q, QuotationEventType type, User actor, String note) {
        eventRepository.save(QuotationEvent.builder().quotation(q).revisionNumber(q.getRevision()).eventType(type)
                .actor(actor).note(note == null ? null : note.length() > 1000 ? note.substring(0, 1000) : note).build());
    }

    private Quotation load(Long id) {
        return quotationRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Quotation not found"));
    }

    private Quotation loadLocked(Long id) {
        Quotation q = load(id);
        bookingRepository.findWithLockById(q.getBooking().getId());
        return q;
    }

    private static void requireDraft(Quotation q) {
        if (q.getStatus() != QuotationStatus.DRAFT) {
            throw new InvalidStateTransitionException("Only a draft quotation can be changed or sent");
        }
    }

    private static void require(UserPrincipal actor, Permission permission) {
        if (!actor.hasPermission(permission)) {
            throw new UnauthorizedActionException("You do not have permission to do this");
        }
    }

    private static void requireViewer(UserPrincipal actor) {
        if (!actor.hasPermission(Permission.PREPARE_QUOTATIONS) && !actor.hasPermission(Permission.APPROVE_COMMERCIAL_EXCEPTIONS)) {
            throw new UnauthorizedActionException("You are not allowed to view quotations");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
