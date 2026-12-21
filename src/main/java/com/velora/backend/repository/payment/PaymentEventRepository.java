package com.velora.backend.repository.payment;

import com.velora.backend.entity.payment.PaymentEvent;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {
    @EntityGraph(attributePaths = {"actor"})
    List<PaymentEvent> findByPaymentRequestProjectIdOrderByIdAsc(Long projectId);
}
