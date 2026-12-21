package com.velora.backend.mapper.payment;

import com.velora.backend.dto.payment.CustomerPaymentsResponse;
import com.velora.backend.dto.payment.PaymentRequestResponse;
import com.velora.backend.dto.payment.PaymentResponse;
import com.velora.backend.entity.payment.Payment;
import com.velora.backend.entity.payment.PaymentRequest;
import com.velora.backend.entity.payment.PaymentStatus;
import com.velora.backend.service.payment.PaymentRules;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    /** Money by state. Only VERIFIED counts as paid; PENDING is shown separately and never added to paid. */
    public record Totals(BigDecimal verified, BigDecimal pending, BigDecimal rejected) {
    }

    public static Totals totals(List<Payment> payments) {
        BigDecimal v = BigDecimal.ZERO.setScale(2), p = BigDecimal.ZERO.setScale(2), r = BigDecimal.ZERO.setScale(2);
        for (Payment x : payments) {
            switch (x.getStatus()) {
                case VERIFIED -> v = v.add(x.getAmount());
                case PENDING_VERIFICATION -> p = p.add(x.getAmount());
                case REJECTED, REVERSED -> r = r.add(x.getAmount());
                default -> { }
            }
        }
        return new Totals(v, p, r);
    }

    public PaymentResponse toResponse(Payment p) {
        PaymentRequest r = p.getPaymentRequest();
        return new PaymentResponse(p.getId(), r.getId(), p.getProject().getId(), p.getProject().getProjectCode(), r.getProject().getBooking().getCustomer().getFullName(),
                r.getCategory(), r.getDescription(), r.getAmount(), p.getAmount(), p.getPaymentDate(), p.getMethod(), p.getReference(), p.getNotes(), p.getStatus(),
                p.isVerificationRequired(), p.getStatus() == PaymentStatus.VERIFIED && !p.isVerificationRequired(),
                p.getRecordedBy().getFullName(), p.getRecordedAt(), p.getDecidedBy() == null ? null : p.getDecidedBy().getFullName(), p.getDecidedAt(), p.getDecisionNote(),
                p.getProofs().stream().map(x -> new PaymentResponse.Proof(x.getId(), x.getFileName(), x.getContentType(), x.getSizeBytes(),
                        x.getUploadedBy().getFullName(), x.getUploadedAt())).toList());
    }

    public PaymentRequestResponse toResponse(PaymentRequest r, List<Payment> payments) {
        Totals t = totals(payments);
        BigDecimal outstanding = r.getAmount().subtract(t.verified()).max(BigDecimal.ZERO);
        BigDecimal recordable = r.getAmount().subtract(t.verified()).subtract(t.pending()).max(BigDecimal.ZERO);
        return new PaymentRequestResponse(r.getId(), r.getProject().getId(), r.getProject().getProjectCode(), r.getProject().getBooking().getCustomer().getFullName(),
                r.getQuotation().getId(), r.getCategory(), r.getDescription(), r.getAmount(), r.isAllowsPartial(), r.getTermsReference(), r.getDueDate(), r.getStatus(),
                PaymentRules.settlement(r.getAmount(), t.verified()), t.verified(), t.pending(), outstanding, recordable, r.getCreatedBy().getFullName(), r.getCreatedAt(),
                r.getSentAt(), r.getCancelReason(), payments.stream().map(this::toResponse).toList());
    }

    /** The only shape a customer receives for a request. */
    public CustomerPaymentsResponse.Request toCustomer(PaymentRequest r, List<Payment> payments) {
        Totals t = totals(payments);
        String status = PaymentRules.settlement(r.getAmount(), t.verified());
        List<CustomerPaymentsResponse.Payment> rows = payments.stream().filter(p -> p.getStatus() != PaymentStatus.WITHDRAWN).map(p -> new CustomerPaymentsResponse.Payment(
                p.getId(), p.getAmount(), p.getPaymentDate(), p.getMethod().name(),
                switch (p.getStatus()) { case VERIFIED -> "RECEIVED"; case PENDING_VERIFICATION -> "AWAITING_CONFIRMATION"; default -> "NOT_ACCEPTED"; },
                p.getStatus() == PaymentStatus.VERIFIED ? "GV-RCT-%06d".formatted(p.getId()) : null, p.getRecordedAt())).toList();
        return new CustomerPaymentsResponse.Request(r.getId(), r.getCategory(), r.getDescription(), r.getAmount(), r.getDueDate(), status, t.verified(), t.pending(),
                r.getAmount().subtract(t.verified()).max(BigDecimal.ZERO), rows);
    }
}
