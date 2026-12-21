package com.velora.backend.dto.quotation;

import com.velora.backend.entity.quotation.QuotationEventType;

import java.time.Instant;
import java.util.List;

public record QuotationHistoryResponse(List<Event> events, List<Revision> revisions) {

    public record Event(Long id, int revision, QuotationEventType type, Long actorId, String actorName, String note,
                        Instant at) {
    }

    /** A frozen copy taken when that revision was sent. Open it with the revisions endpoint. */
    public record Revision(int revision, Long createdById, String createdByName, Instant createdAt) {
    }
}
