package com.velora.backend.repository.payment;

import com.velora.backend.entity.payment.Payment;
import com.velora.backend.entity.payment.PaymentStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    @Override
    @EntityGraph(attributePaths = {"paymentRequest", "paymentRequest.project", "paymentRequest.project.booking", "paymentRequest.project.booking.customer", "recordedBy", "decidedBy"})
    Optional<Payment> findById(Long id);

    @EntityGraph(attributePaths = {"recordedBy", "decidedBy"})
    List<Payment> findByPaymentRequestIdOrderByIdAsc(Long requestId);

    @EntityGraph(attributePaths = {"recordedBy", "decidedBy"})
    List<Payment> findByPaymentRequestIdInOrderByIdAsc(Collection<Long> requestIds);

    @EntityGraph(attributePaths = {"paymentRequest", "paymentRequest.project", "paymentRequest.project.booking", "paymentRequest.project.booking.customer", "recordedBy", "decidedBy"})
    Page<Payment> findByStatus(PaymentStatus status, Pageable pageable);

    boolean existsByPaymentRequestIdAndAmountAndPaymentDateAndMethodAndStatusIn(Long requestId, java.math.BigDecimal amount, java.time.LocalDate date,
                                                                                 com.velora.backend.entity.payment.PaymentMethod method, Collection<PaymentStatus> statuses);

    boolean existsByMethodAndReferenceIgnoreCaseAndStatusIn(com.velora.backend.entity.payment.PaymentMethod method, String reference, Collection<PaymentStatus> statuses);

    boolean existsByPaymentRequestIdAndStatusIn(Long requestId, Collection<PaymentStatus> statuses);
}
