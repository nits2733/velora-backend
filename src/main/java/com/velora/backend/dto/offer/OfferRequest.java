package com.velora.backend.dto.offer;

import com.velora.backend.entity.offer.OfferTargetType;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Create / update body. Limits and rules are checked in {@code OfferService} (so create and update share one
 * path): title required and at most 120 characters, eyebrow 40, subtitle 200, ctaLabel 40, imageUrl 1000;
 * {@code endsAt} after {@code startsAt}; {@code price} below {@code originalPrice} (both 0 to 99,999,999.99, and an original price needs a price); {@code priceLabel} 40, {@code footnote} 100; {@code targetValue} is a category id, required for SERVICE and CATEGORY
 * and absent for the other types. {@code imagePublicId} is optional: it is worked out from a Velora Cloudinary
 * URL when omitted. On PUT, a field that is not in the body keeps its value and an explicit null clears it.
 */
public record OfferRequest(
        String eyebrow,
        String title,
        String subtitle,
        String imageUrl,
        String imagePublicId,
        String ctaLabel,
        OfferTargetType targetType,
        String targetValue,
        Instant startsAt,
        Instant endsAt,
        Boolean active,
        Integer sortOrder,
        BigDecimal originalPrice,
        BigDecimal price,
        String priceLabel,
        String footnote
) {
    /** The shape before the price block. */
    public OfferRequest(String eyebrow, String title, String subtitle, String imageUrl, String imagePublicId,
                        String ctaLabel, OfferTargetType targetType, String targetValue, Instant startsAt,
                        Instant endsAt, Boolean active, Integer sortOrder) {
        this(eyebrow, title, subtitle, imageUrl, imagePublicId, ctaLabel, targetType, targetValue, startsAt, endsAt,
                active, sortOrder, null, null, null, null);
    }
}

