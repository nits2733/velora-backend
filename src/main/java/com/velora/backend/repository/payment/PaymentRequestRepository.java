package com.velora.backend.repository.payment;

import com.velora.backend.entity.payment.PaymentCategory;
import com.velora.backend.entity.payment.PaymentRequest;
import com.velora.backend.entity.payment.PaymentRequestStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface PaymentRequestRepository extends JpaRepository<PaymentRequest, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PaymentRequest> findWithLockById(Long id);

    @Override
    @EntityGraph(attributePaths = {"project", "project.booking", "project.booking.customer", "quotation", "createdBy"})
    Optional<PaymentRequest> findById(Long id);

    @EntityGraph(attributePaths = {"project", "project.booking", "project.booking.customer", "quotation", "createdBy"})
    List<PaymentRequest> findByProjectIdOrderByIdAsc(Long projectId);

    List<PaymentRequest> findByProjectIdAndStatusNot(Long projectId, PaymentRequestStatus status);

    List<PaymentRequest> findByProjectIdAndCategoryAndStatus(Long projectId, PaymentCategory category, PaymentRequestStatus status);
}
