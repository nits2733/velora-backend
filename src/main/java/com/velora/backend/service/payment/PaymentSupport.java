package com.velora.backend.service.payment;

import com.velora.backend.entity.payment.Payment;
import com.velora.backend.entity.payment.PaymentEvent;
import com.velora.backend.entity.payment.PaymentEventType;
import com.velora.backend.entity.payment.PaymentRequest;
import com.velora.backend.entity.payment.PaymentStatus;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.payment.PaymentEventRepository;
import com.velora.backend.repository.payment.PaymentRepository;
import com.velora.backend.repository.payment.PaymentRequestRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Loading, locking and append-only event recording shared by the payment services. */
@Component
@RequiredArgsConstructor
class PaymentSupport {

    static final ZoneId OPS_ZONE = ZoneId.of("Asia/Kolkata");
    static final List<PaymentStatus> LIVE = List.of(PaymentStatus.PENDING_VERIFICATION, PaymentStatus.VERIFIED);

    private final PaymentRequestRepository requestRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentEventRepository eventRepository;
    private final UserRepository userRepository;

    static LocalDate today() {
        return LocalDate.now(OPS_ZONE);
    }

    User user(UserPrincipal actor) {
        return userRepository.findById(actor.getId()).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    /** Serialises everything that changes one request's money, then returns the fully loaded request. */
    PaymentRequest lockRequest(Long id) {
        requestRepository.findWithLockById(id).orElseThrow(() -> new ResourceNotFoundException("Payment request not found"));
        return requestRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment request not found"));
    }

    Payment payment(Long id) {
        return paymentRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
    }

    void requireLiveProject(PaymentRequest r) {
        if (!r.getProject().getStatus().isLive()) {
            throw new InvalidStateTransitionException("This project is cancelled");
        }
    }

    void event(PaymentRequest r, Payment p, PaymentEventType type, User actor, String note) {
        eventRepository.save(PaymentEvent.builder().paymentRequest(r).payment(p).eventType(type).actor(actor)
                .note(note == null ? null : note.length() > 1000 ? note.substring(0, 1000) : note).build());
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
