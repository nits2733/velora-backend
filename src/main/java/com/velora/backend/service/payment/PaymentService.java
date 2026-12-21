package com.velora.backend.service.payment;

import com.velora.backend.dto.payment.PaymentResponse;
import com.velora.backend.dto.payment.RecordPaymentRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.commercial.CommercialSettings;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.payment.Payment;
import com.velora.backend.entity.payment.PaymentEventType;
import com.velora.backend.entity.payment.PaymentMethod;
import com.velora.backend.entity.payment.PaymentProof;
import com.velora.backend.entity.payment.PaymentProofContent;
import com.velora.backend.entity.payment.PaymentRequest;
import com.velora.backend.entity.payment.PaymentRequestStatus;
import com.velora.backend.entity.payment.PaymentStatus;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.payment.PaymentMapper;
import com.velora.backend.repository.commercial.CommercialSettingsRepository;
import com.velora.backend.repository.payment.PaymentProofContentRepository;
import com.velora.backend.repository.payment.PaymentProofRepository;
import com.velora.backend.repository.payment.PaymentRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.util.PageResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Payments received outside the system and recorded here. A payment never exists without proof, is never edited, and
 * only counts as paid once VERIFIED. Whoever records a payment can never be the one who verifies it.
 */
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentProofRepository proofRepository;
    private final PaymentProofContentRepository contentRepository;
    private final CommercialSettingsRepository settingsRepository;
    private final PaymentSupport support;
    private final ProofValidator proofValidator;
    private final PaymentMapper mapper;
    private final PaymentNotifier notifier;
    private final AuditLogService auditLogService;

    public record ProofFile(String fileName, String contentType, byte[] bytes) {
    }

    @Transactional
    public PaymentResponse record(UserPrincipal actor, Long requestId, RecordPaymentRequest in, List<MultipartFile> files) {
        PaymentAccess.requireRecord(actor);
        List<ProofValidator.Proof> proofs = validateProofs(files);
        PaymentRequest r = support.lockRequest(requestId);
        if (r.getStatus() != PaymentRequestStatus.SENT) {
            throw new InvalidStateTransitionException("Payments can only be recorded against a request that has been sent");
        }
        support.requireLiveProject(r);
        BigDecimal amount = PaymentRules.money(in.amount(), "Amount");
        if (in.paymentDate().isAfter(PaymentSupport.today())) {
            throw new IllegalArgumentException("Payment date cannot be in the future");
        }
        String reference = PaymentSupport.blankToNull(in.reference());
        if (reference == null && in.method() != PaymentMethod.CASH) {
            throw new IllegalArgumentException("A transaction reference is required for this payment method");
        }
        PaymentMapper.Totals t = PaymentMapper.totals(paymentRepository.findByPaymentRequestIdOrderByIdAsc(requestId));
        BigDecimal recordable = r.getAmount().subtract(t.verified()).subtract(t.pending());
        if (amount.compareTo(recordable) > 0) {
            throw new IllegalArgumentException("Amount exceeds the balance that can still be recorded (" + recordable.max(BigDecimal.ZERO).toPlainString() + ")");
        }
        if (!r.isAllowsPartial() && amount.compareTo(r.getAmount()) != 0) {
            throw new IllegalArgumentException("This request must be paid in full; partial payments are not allowed for it");
        }
        if (reference != null && paymentRepository.existsByMethodAndReferenceIgnoreCaseAndStatusIn(in.method(), reference, PaymentSupport.LIVE)) {
            throw new DuplicateResourceException("A payment with this reference is already recorded");
        }
        if (paymentRepository.existsByPaymentRequestIdAndAmountAndPaymentDateAndMethodAndStatusIn(requestId, amount, in.paymentDate(), in.method(), PaymentSupport.LIVE)) {
            throw new DuplicateResourceException("An identical payment is already recorded for this request");
        }
        CommercialSettings s = settingsRepository.findById(CommercialSettings.ROW_ID).orElse(null);
        boolean needsDirector = PaymentRules.requiresVerification(amount, s == null ? null : s.getPaymentVerificationThreshold(),
                s == null ? null : s.getPaymentThresholdBoundary());
        User u = support.user(actor);
        Payment p = paymentRepository.save(Payment.builder().paymentRequest(r).project(r.getProject()).amount(amount).paymentDate(in.paymentDate())
                .method(in.method()).reference(reference).notes(PaymentSupport.blankToNull(in.notes()))
                .status(needsDirector ? PaymentStatus.PENDING_VERIFICATION : PaymentStatus.VERIFIED).verificationRequired(needsDirector)
                .recordedBy(u).recordedAt(Instant.now()).build());
        support.event(r, p, PaymentEventType.PAYMENT_RECORDED, u, amount.toPlainString() + " via " + in.method());
        List<PaymentProof> saved = new ArrayList<>();
        for (ProofValidator.Proof f : proofs) {
            saved.add(store(p, f, u));
            support.event(r, p, PaymentEventType.PROOF_ATTACHED, u, f.fileName());
        }
        p.setProofs(saved);
        auditLogService.record(AuditAction.PAYMENT_RECORDED, "PAYMENT", p.getId(), "Recorded " + amount.toPlainString() + " for " + r.getProject().getProjectCode());
        auditLogService.record(AuditAction.PAYMENT_PROOF_ATTACHED, "PAYMENT", p.getId(), saved.size() + " proof file(s)");
        if (needsDirector) {
            support.event(r, p, PaymentEventType.VERIFICATION_REQUESTED, u, null);
            notifier.toDirectors(p);
        } else {
            support.event(r, p, PaymentEventType.AUTO_ACCEPTED, u, "Below the verification threshold");
            confirmedToCustomer(p);
        }
        return mapper.toResponse(p);
    }

    @Transactional
    public PaymentResponse addProof(UserPrincipal actor, Long paymentId, List<MultipartFile> files) {
        PaymentAccess.requireRecord(actor);
        List<ProofValidator.Proof> proofs = validateProofs(files);
        Payment p = lockedPayment(paymentId);
        if (p.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            throw new InvalidStateTransitionException("Proof can only be added while the payment is waiting for verification");
        }
        if (p.getProofs().size() + proofs.size() > ProofValidator.MAX_FILES) {
            throw new IllegalArgumentException("A payment can have at most " + ProofValidator.MAX_FILES + " proof files");
        }
        User u = support.user(actor);
        Set<String> have = new HashSet<>();
        p.getProofs().forEach(x -> have.add(x.getSha256()));
        for (ProofValidator.Proof f : proofs) {
            if (!have.add(f.sha256())) {
                throw new DuplicateResourceException("This proof file is already attached");
            }
            p.getProofs().add(store(p, f, u));
            support.event(p.getPaymentRequest(), p, PaymentEventType.PROOF_ATTACHED, u, f.fileName());
        }
        auditLogService.record(AuditAction.PAYMENT_PROOF_ATTACHED, "PAYMENT", p.getId(), proofs.size() + " proof file(s) added");
        return mapper.toResponse(p);
    }

    @Transactional
    public PaymentResponse verify(UserPrincipal actor, Long paymentId, String note) {
        Payment p = decide(actor, paymentId);
        User u = support.user(actor);
        p.setStatus(PaymentStatus.VERIFIED);
        stamp(p, u, PaymentSupport.blankToNull(note));
        PaymentRequest r = p.getPaymentRequest();
        support.event(r, p, PaymentEventType.VERIFIED, u, note);
        auditLogService.record(AuditAction.PAYMENT_VERIFIED, "PAYMENT", p.getId(), "Verified " + p.getAmount().toPlainString() + " for " + r.getProject().getProjectCode());
        confirmedToCustomer(p);
        notifier.toRecorder(p, "Payment verified", p.getAmount().toPlainString() + " for " + r.getProject().getProjectCode() + " was verified");
        return mapper.toResponse(p);
    }

    @Transactional
    public PaymentResponse reject(UserPrincipal actor, Long paymentId, String reason) {
        Payment p = decide(actor, paymentId);
        User u = support.user(actor);
        p.setStatus(PaymentStatus.REJECTED);
        stamp(p, u, reason.trim());
        PaymentRequest r = p.getPaymentRequest();
        support.event(r, p, PaymentEventType.REJECTED, u, reason);
        auditLogService.record(AuditAction.PAYMENT_REJECTED, "PAYMENT", p.getId(), "Rejected " + p.getAmount().toPlainString() + " for " + r.getProject().getProjectCode());
        notifier.toCustomer(r, NotificationType.PAYMENT_NOT_ACCEPTED, "Payment could not be accepted",
                "We could not accept a recorded payment of Rs " + p.getAmount().toPlainString() + ". Please contact us.");
        notifier.toRecorder(p, "Payment rejected", p.getAmount().toPlainString() + " for " + r.getProject().getProjectCode() + " was rejected: " + reason);
        return mapper.toResponse(p);
    }

    /** The recorder takes back their own entry before a Director has decided on it. */
    @Transactional
    public PaymentResponse withdraw(UserPrincipal actor, Long paymentId, String reason) {
        PaymentAccess.requireRecord(actor);
        Payment p = lockedPayment(paymentId);
        if (!p.getRecordedBy().getId().equals(actor.getId())) {
            throw new UnauthorizedActionException("Only the person who recorded a payment can withdraw it");
        }
        if (p.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            throw new InvalidStateTransitionException("Only a payment waiting for verification can be withdrawn");
        }
        User u = support.user(actor);
        p.setStatus(PaymentStatus.WITHDRAWN);
        stamp(p, u, reason.trim());
        support.event(p.getPaymentRequest(), p, PaymentEventType.WITHDRAWN, u, reason);
        auditLogService.record(AuditAction.PAYMENT_CORRECTED, "PAYMENT", p.getId(), "Withdrew payment");
        return mapper.toResponse(p);
    }

    /** A Director undoes a payment that was already counted as paid. The record stays; it stops counting. */
    @Transactional
    public PaymentResponse reverse(UserPrincipal actor, Long paymentId, String reason) {
        PaymentAccess.requireVerify(actor);
        Payment p = lockedPayment(paymentId);
        if (p.getStatus() != PaymentStatus.VERIFIED) {
            throw new InvalidStateTransitionException("Only a verified payment can be reversed");
        }
        if (p.getRecordedBy().getId().equals(actor.getId())) {
            throw new UnauthorizedActionException("You cannot reverse a payment you recorded yourself");
        }
        User u = support.user(actor);
        p.setStatus(PaymentStatus.REVERSED);
        stamp(p, u, reason.trim());
        support.event(p.getPaymentRequest(), p, PaymentEventType.REVERSED, u, reason);
        auditLogService.record(AuditAction.PAYMENT_CORRECTED, "PAYMENT", p.getId(), "Reversed verified payment");
        return mapper.toResponse(p);
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> queue(UserPrincipal actor, int page, int size) {
        PaymentAccess.requireVerify(actor);
        return PageResponse.from(paymentRepository.findByStatus(PaymentStatus.PENDING_VERIFICATION,
                PageRequest.of(page, size, Sort.by("recordedAt").ascending().and(Sort.by("id").ascending()))).map(mapper::toResponse));
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UserPrincipal actor, Long paymentId) {
        PaymentAccess.requireRead(actor);
        return mapper.toResponse(support.payment(paymentId));
    }

    /** Proof bytes: only people who record or verify payments. Never a public URL. */
    @Transactional(readOnly = true)
    public ProofFile proofContent(UserPrincipal actor, Long paymentId, Long proofId) {
        if (!PaymentAccess.canRecord(actor) && !PaymentAccess.canVerify(actor)) {
            throw new UnauthorizedActionException("You may not view payment proofs");
        }
        PaymentProof proof = proofRepository.findByIdAndPaymentId(proofId, paymentId).orElseThrow(() -> new ResourceNotFoundException("Proof not found"));
        PaymentProofContent c = contentRepository.findById(proofId).orElseThrow(() -> new ResourceNotFoundException("Proof not found"));
        return new ProofFile(proof.getFileName(), proof.getContentType(), c.getContent());
    }

    /** Director decision gate: right permission, pending, and never the recorder (four-eyes). */
    private Payment decide(UserPrincipal actor, Long paymentId) {
        PaymentAccess.requireVerify(actor);
        Payment p = lockedPayment(paymentId);
        if (p.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            throw new InvalidStateTransitionException("This payment is not waiting for verification");
        }
        if (p.getRecordedBy().getId().equals(actor.getId())) {
            throw new UnauthorizedActionException("You cannot decide on a payment you recorded yourself");
        }
        return p;
    }

    private Payment lockedPayment(Long paymentId) {
        Payment p = support.payment(paymentId);
        support.lockRequest(p.getPaymentRequest().getId());
        return support.payment(paymentId);
    }

    private static void stamp(Payment p, User u, String note) {
        p.setDecidedBy(u);
        p.setDecidedAt(Instant.now());
        p.setDecisionNote(note);
    }

    private void confirmedToCustomer(Payment p) {
        notifier.toCustomer(p.getPaymentRequest(), NotificationType.PAYMENT_CONFIRMED, "Payment received",
                "We have received your payment of Rs " + p.getAmount().toPlainString() + ". Receipt GV-RCT-%06d".formatted(p.getId()));
    }

    private List<ProofValidator.Proof> validateProofs(List<MultipartFile> files) {
        List<MultipartFile> real = files == null ? List.of() : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (real.isEmpty()) {
            throw new IllegalArgumentException("Proof of payment is required");
        }
        if (real.size() > ProofValidator.MAX_FILES) {
            throw new IllegalArgumentException("At most " + ProofValidator.MAX_FILES + " proof files are allowed");
        }
        List<ProofValidator.Proof> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MultipartFile f : real) {
            ProofValidator.Proof pr = proofValidator.validate(f);
            if (!seen.add(pr.sha256())) {
                throw new IllegalArgumentException("The same proof file was attached twice");
            }
            out.add(pr);
        }
        return out;
    }

    private PaymentProof store(Payment p, ProofValidator.Proof f, User u) {
        PaymentProof proof = proofRepository.save(PaymentProof.builder().payment(p).fileName(f.fileName()).contentType(f.contentType()).sizeBytes(f.bytes().length)
                .sha256(f.sha256()).uploadedBy(u).uploadedAt(Instant.now()).build());
        contentRepository.save(PaymentProofContent.builder().proofId(proof.getId()).content(f.bytes()).build());
        return proof;
    }
}
