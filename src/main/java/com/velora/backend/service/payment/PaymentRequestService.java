package com.velora.backend.service.payment;

import com.velora.backend.dto.payment.CreatePaymentRequestRequest;
import com.velora.backend.dto.payment.CustomerPaymentsResponse;
import com.velora.backend.dto.payment.PaymentHistoryResponse;
import com.velora.backend.dto.payment.PaymentRequestResponse;
import com.velora.backend.dto.payment.ProjectPaymentsResponse;
import com.velora.backend.dto.payment.UpdatePaymentRequestRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.payment.Payment;
import com.velora.backend.entity.payment.PaymentCategory;
import com.velora.backend.entity.payment.PaymentEventType;
import com.velora.backend.entity.payment.PaymentRequest;
import com.velora.backend.entity.payment.PaymentRequestStatus;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.payment.PaymentMapper;
import com.velora.backend.repository.payment.PaymentEventRepository;
import com.velora.backend.repository.payment.PaymentRepository;
import com.velora.backend.repository.payment.PaymentRequestRepository;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.project.AdvancePaymentGate;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Payment requests: what Grihvasu asks a customer to pay, always tied to the accepted quotation. Amounts and schedules are entered by staff, never invented here. */
@Service
@RequiredArgsConstructor
public class PaymentRequestService {

    private final PaymentRequestRepository requestRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentEventRepository eventRepository;
    private final ProjectRepository projectRepository;
    private final PaymentSupport support;
    private final PaymentMapper mapper;
    private final PaymentNotifier notifier;
    private final AuditLogService auditLogService;
    private final AdvancePaymentGate gate;

    @Transactional
    public PaymentRequestResponse create(UserPrincipal actor, Long projectId, CreatePaymentRequestRequest in) {
        PaymentAccess.requireRecord(actor);
        projectRepository.findWithLockById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        Project project = projectRepository.findById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!project.getStatus().isLive()) {
            throw new InvalidStateTransitionException("This project is cancelled");
        }
        if (project.getQuotation().getStatus() != QuotationStatus.ACCEPTED) {
            throw new InvalidStateTransitionException("Payments can only be requested against an accepted quotation");
        }
        BigDecimal amount = PaymentRules.money(in.amount(), "Amount");
        String terms = terms(actor, project, in.termsReference());
        checkCategoryAndCeiling(project, in.category(), amount, null);
        User u = support.user(actor);
        PaymentRequest r = requestRepository.save(PaymentRequest.builder().project(project).quotation(project.getQuotation()).category(in.category())
                .description(in.description().trim()).amount(amount).allowsPartial(Boolean.TRUE.equals(in.allowsPartial())).termsReference(terms)
                .dueDate(in.dueDate()).status(PaymentRequestStatus.DRAFT).createdBy(u).build());
        support.event(r, null, PaymentEventType.REQUEST_CREATED, u, in.category() + " " + amount.toPlainString());
        auditLogService.record(AuditAction.PAYMENT_REQUEST_CREATED, "PAYMENT_REQUEST", r.getId(),
                "Created " + in.category() + " request of " + amount.toPlainString() + " for " + project.getProjectCode());
        return view(r);
    }

    @Transactional
    public PaymentRequestResponse update(UserPrincipal actor, Long id, UpdatePaymentRequestRequest in) {
        PaymentAccess.requireRecord(actor);
        PaymentRequest r = support.lockRequest(id);
        if (r.getStatus() != PaymentRequestStatus.DRAFT) {
            throw new InvalidStateTransitionException("Only a draft request can be edited");
        }
        support.requireLiveProject(r);
        BigDecimal amount = PaymentRules.money(in.amount(), "Amount");
        String terms = in.termsReference().trim();
        if (!terms.equals(r.getTermsReference()) && !actor.hasPermission(Permission.MANAGE_PAYMENT_TERMS)) {
            throw new UnauthorizedActionException("Only a Director may change payment terms");
        }
        checkCategoryAndCeiling(r.getProject(), r.getCategory(), amount, r.getId());
        r.setDescription(in.description().trim());
        r.setAmount(amount);
        r.setAllowsPartial(Boolean.TRUE.equals(in.allowsPartial()));
        r.setTermsReference(terms);
        r.setDueDate(in.dueDate());
        support.event(r, null, PaymentEventType.REQUEST_CHANGED, support.user(actor), "Amount " + amount.toPlainString());
        auditLogService.record(AuditAction.PAYMENT_REQUEST_CHANGED, "PAYMENT_REQUEST", r.getId(), "Edited draft payment request");
        return view(r);
    }

    @Transactional
    public PaymentRequestResponse send(UserPrincipal actor, Long id) {
        PaymentAccess.requireRecord(actor);
        PaymentRequest r = support.lockRequest(id);
        if (r.getStatus() != PaymentRequestStatus.DRAFT) {
            throw new InvalidStateTransitionException("Only a draft request can be sent");
        }
        support.requireLiveProject(r);
        User u = support.user(actor);
        r.setStatus(PaymentRequestStatus.SENT);
        r.setSentBy(u);
        r.setSentAt(Instant.now());
        support.event(r, null, PaymentEventType.REQUEST_SENT, u, null);
        auditLogService.record(AuditAction.PAYMENT_REQUEST_CHANGED, "PAYMENT_REQUEST", r.getId(), "Sent payment request to customer");
        notifier.toCustomer(r, NotificationType.PAYMENT_REQUESTED, "Payment requested",
                "A payment of Rs " + r.getAmount().toPlainString() + " is requested: " + r.getDescription());
        return view(r);
    }

    @Transactional
    public PaymentRequestResponse cancel(UserPrincipal actor, Long id, String reason) {
        PaymentAccess.requireRecord(actor);
        PaymentRequest r = support.lockRequest(id);
        if (r.getStatus() == PaymentRequestStatus.CANCELLED) {
            throw new InvalidStateTransitionException("This request is already cancelled");
        }
        if (paymentRepository.existsByPaymentRequestIdAndStatusIn(id, PaymentSupport.LIVE)) {
            throw new InvalidStateTransitionException("This request has pending or verified payments. Withdraw or reverse them first");
        }
        User u = support.user(actor);
        r.setStatus(PaymentRequestStatus.CANCELLED);
        r.setCancelledBy(u);
        r.setCancelledAt(Instant.now());
        r.setCancelReason(reason.trim());
        support.event(r, null, PaymentEventType.REQUEST_CANCELLED, u, reason);
        auditLogService.record(AuditAction.PAYMENT_REQUEST_CHANGED, "PAYMENT_REQUEST", r.getId(), "Cancelled payment request");
        return view(r);
    }

    @Transactional(readOnly = true)
    public ProjectPaymentsResponse overview(UserPrincipal actor, Long projectId) {
        PaymentAccess.requireRead(actor);
        Project p = projectRepository.findById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        List<PaymentRequest> requests = requestRepository.findByProjectIdOrderByIdAsc(projectId);
        Map<Long, List<Payment>> byRequest = group(requests);
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        BigDecimal requested = zero, paid = zero, pending = zero, rejected = zero, outstanding = zero;
        List<PaymentRequestResponse> out = new ArrayList<>();
        for (PaymentRequest r : requests) {
            List<Payment> ps = byRequest.getOrDefault(r.getId(), List.of());
            PaymentRequestResponse resp = mapper.toResponse(r, ps);
            out.add(resp);
            rejected = rejected.add(PaymentMapper.totals(ps).rejected());
            if (r.getStatus() != PaymentRequestStatus.CANCELLED) {
                requested = requested.add(r.getAmount());
                paid = paid.add(resp.verifiedAmount());
                pending = pending.add(resp.pendingAmount());
                if (r.getStatus() == PaymentRequestStatus.SENT) {
                    outstanding = outstanding.add(resp.outstandingAmount());
                }
            }
        }
        return new ProjectPaymentsResponse(p.getId(), p.getProjectCode(), p.getQuotation().getTotalAmount(), requested, paid, pending, outstanding, rejected,
                gate.isSatisfied(p), out);
    }

    @Transactional(readOnly = true)
    public PaymentHistoryResponse history(UserPrincipal actor, Long projectId) {
        PaymentAccess.requireRead(actor);
        projectRepository.findById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        return new PaymentHistoryResponse(eventRepository.findByPaymentRequestProjectIdOrderByIdAsc(projectId).stream()
                .map(e -> new PaymentHistoryResponse.Event(e.getId(), e.getPaymentRequest().getId(), e.getPayment() == null ? null : e.getPayment().getId(),
                        e.getEventType().name(), e.getActor().getFullName(), e.getNote(), e.getCreatedAt())).toList());
    }

    /** Customer view: only requests that were sent to them, only their own project (anything else is a 404). */
    @Transactional(readOnly = true)
    public CustomerPaymentsResponse customerView(Long customerId, Long bookingId) {
        Project p = projectRepository.findByBookingId(bookingId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!p.getBooking().getCustomer().getId().equals(customerId)) {
            throw new ResourceNotFoundException("Project not found");
        }
        List<PaymentRequest> sent = requestRepository.findByProjectIdOrderByIdAsc(p.getId()).stream()
                .filter(r -> r.getStatus() == PaymentRequestStatus.SENT).toList();
        Map<Long, List<Payment>> byRequest = group(sent);
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        BigDecimal req = zero, paid = zero, await = zero, out = zero;
        List<CustomerPaymentsResponse.Request> rows = new ArrayList<>();
        for (PaymentRequest r : sent) {
            CustomerPaymentsResponse.Request row = mapper.toCustomer(r, byRequest.getOrDefault(r.getId(), List.of()));
            rows.add(row);
            req = req.add(row.amount());
            paid = paid.add(row.paidAmount());
            await = await.add(row.awaitingConfirmationAmount());
            out = out.add(row.outstandingAmount());
        }
        return new CustomerPaymentsResponse(req, paid, await, out, rows);
    }

    private Map<Long, List<Payment>> group(List<PaymentRequest> requests) {
        Map<Long, List<Payment>> m = new HashMap<>();
        if (!requests.isEmpty()) {
            paymentRepository.findByPaymentRequestIdInOrderByIdAsc(requests.stream().map(PaymentRequest::getId).toList())
                    .forEach(x -> m.computeIfAbsent(x.getPaymentRequest().getId(), k -> new ArrayList<>()).add(x));
        }
        return m;
    }

    private PaymentRequestResponse view(PaymentRequest r) {
        return mapper.toResponse(r, paymentRepository.findByPaymentRequestIdOrderByIdAsc(r.getId()));
    }

    /** Copies the accepted quotation's terms; staff cannot rewrite them (a Director duty). Never manufactures terms. */
    private String terms(UserPrincipal actor, Project project, String supplied) {
        String quoted = PaymentSupport.blankToNull(project.getQuotation().getPaymentTerms());
        String given = PaymentSupport.blankToNull(supplied);
        if (given == null) {
            if (quoted == null) {
                throw new IllegalArgumentException("The accepted quotation has no payment terms. Enter the terms reference for this request");
            }
            return quoted;
        }
        if (quoted != null && !quoted.equals(given) && !actor.hasPermission(Permission.MANAGE_PAYMENT_TERMS)) {
            throw new UnauthorizedActionException("Only a Director may use payment terms different from the accepted quotation");
        }
        return given;
    }

    private void checkCategoryAndCeiling(Project project, PaymentCategory category, BigDecimal amount, Long excludeId) {
        List<PaymentRequest> existing = requestRepository.findByProjectIdAndStatusNot(project.getId(), PaymentRequestStatus.CANCELLED).stream()
                .filter(x -> !x.getId().equals(excludeId)).toList();
        if ((category == PaymentCategory.BOOKING_ADVANCE || category == PaymentCategory.FINAL) && existing.stream().anyMatch(x -> x.getCategory() == category)) {
            throw new DuplicateResourceException("This project already has a " + category + " payment request");
        }
        BigDecimal total = existing.stream().map(PaymentRequest::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).add(amount);
        if (total.compareTo(project.getQuotation().getTotalAmount()) > 0) {
            throw new IllegalArgumentException("Requests would total " + total.toPlainString() + ", above the accepted quotation total of "
                    + project.getQuotation().getTotalAmount().toPlainString());
        }
    }
}
