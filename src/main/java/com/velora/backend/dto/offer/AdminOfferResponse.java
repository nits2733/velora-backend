package com.velora.backend.dto.offer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.velora.backend.entity.offer.OfferStatus;
import com.velora.backend.entity.offer.OfferTargetType;

import java.math.BigDecimal;
import java.time.Instant;

/** Every field of an offer plus its computed {@code status}. Null fields are sent as null. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record AdminOfferResponse(
        Long id,
        String eyebrow,
        String title,
        String subtitle,
        String imageUrl,
        String imagePublicId,
        String ctaLabel,
        OfferTargetType targetType,
        String targetValue,
        BigDecimal originalPrice,
        BigDecimal price,
        String priceLabel,
        String footnote,
        Instant startsAt,
        Instant endsAt,
        boolean active,

        int sortOrder,
        OfferStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
