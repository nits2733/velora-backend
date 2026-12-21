package com.velora.backend.dto.estimate;

import com.velora.backend.entity.quotation.CostCategory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** INTERNAL. Never returned to a customer. */
public record EstimateInputResponse(
        Long id,
        Long bookingId,
        Long siteVisitId,
        Long submittedById,
        String submittedByName,
        String technicalNotes,
        List<Item> items,
        List<Media> media,
        BigDecimal total,
        Instant createdAt,
        Instant updatedAt
) {
    public record Item(Long id, CostCategory kind, String description, BigDecimal quantity, String unit,
                       BigDecimal unitCost, BigDecimal amount) {
    }

    public record Media(Long id, String url, String caption, Instant createdAt) {
    }
}
