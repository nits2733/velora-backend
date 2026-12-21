package com.velora.backend.repository.payment;

import com.velora.backend.entity.payment.PaymentProof;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentProofRepository extends JpaRepository<PaymentProof, Long> {
    @EntityGraph(attributePaths = {"uploadedBy"})
    List<PaymentProof> findByPaymentIdOrderByIdAsc(Long paymentId);

    Optional<PaymentProof> findByIdAndPaymentId(Long id, Long paymentId);

    long countByPaymentId(Long paymentId);

    boolean existsByPaymentIdAndSha256(Long paymentId, String sha256);
}
