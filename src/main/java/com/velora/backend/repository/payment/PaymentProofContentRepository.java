package com.velora.backend.repository.payment;

import com.velora.backend.entity.payment.PaymentProofContent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentProofContentRepository extends JpaRepository<PaymentProofContent, Long> {
}
