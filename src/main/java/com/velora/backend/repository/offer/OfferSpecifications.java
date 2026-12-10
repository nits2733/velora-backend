package com.velora.backend.repository.offer;

import com.velora.backend.entity.offer.Offer;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

public final class OfferSpecifications {

    private OfferSpecifications() {
    }

    /** Switched on, already started (or no start) and not yet ended (or no end). */
    public static Specification<Offer> liveAt(Instant now) {
        return (root, query, cb) -> cb.and(
                cb.isTrue(root.get("active")),
                cb.or(cb.isNull(root.get("startsAt")), cb.lessThanOrEqualTo(root.get("startsAt"), now)),
                cb.or(cb.isNull(root.get("endsAt")), cb.greaterThan(root.get("endsAt"), now)));
    }
}
