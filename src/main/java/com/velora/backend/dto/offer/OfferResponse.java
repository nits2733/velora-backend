package com.velora.backend.dto.offer;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;

/** What the customer app sees. Null fields are sent as null (not omitted). */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record OfferResponse(
        Long id,
        String eyebrow,
        String title,
        String subtitle,
        String imageUrl,
        String ctaLabel,
        String targetType,
        String targetValue,
        Instant endsAt,
        BigDecimal originalPrice,
        BigDecimal price,
        String priceLabel,
        String footnote
) {
    /** The shape before the price block. */
    public OfferResponse(Long id, String eyebrow, String title, String subtitle, String imageUrl, String ctaLabel,
                         String targetType, String targetValue, Instant endsAt) {
        this(id, eyebrow, title, subtitle, imageUrl, ctaLabel, targetType, targetValue, endsAt, null, null, null, null);
    }
}

