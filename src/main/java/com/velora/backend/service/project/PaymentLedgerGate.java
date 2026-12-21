package com.velora.backend.service.project;

import com.velora.backend.entity.payment.PaymentCategory;
import com.velora.backend.entity.payment.PaymentRequestStatus;
import com.velora.backend.entity.payment.PaymentStatus;
import com.velora.backend.entity.project.Project;
import com.velora.backend.repository.payment.PaymentRepository;
import com.velora.backend.repository.payment.PaymentRequestRepository;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The advance is met only when the project's sent BOOKING_ADVANCE request is covered by VERIFIED payments. Pending,
 * rejected, withdrawn and reversed payments never count, and no arbitrary amount can satisfy it.
 */
@Component
@RequiredArgsConstructor
public class PaymentLedgerGate implements AdvancePaymentGate {

    private final PaymentRequestRepository requestRepository;
    private final PaymentRepository paymentRepository;

    @Override
    public boolean isSatisfied(Project project) {
        return requestRepository.findByProjectIdAndCategoryAndStatus(project.getId(), PaymentCategory.BOOKING_ADVANCE, PaymentRequestStatus.SENT).stream()
                .anyMatch(r -> paymentRepository.findByPaymentRequestIdOrderByIdAsc(r.getId()).stream()
                        .filter(p -> p.getStatus() == PaymentStatus.VERIFIED).map(p -> p.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add)
                        .compareTo(r.getAmount()) >= 0);
    }
}
