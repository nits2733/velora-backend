package com.velora.backend.dto.payment;

import java.time.Instant;
import java.util.List;

public record PaymentHistoryResponse(List<Event> events) {
    public record Event(Long id, Long paymentRequestId, Long paymentId, String type, String actorName, String note, Instant at) {
    }
}
