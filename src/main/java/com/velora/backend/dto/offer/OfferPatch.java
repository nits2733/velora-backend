package com.velora.backend.dto.offer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.HashSet;
import java.util.Set;

/**
 * A PUT body together with which fields were actually present, so "omitted" (keep) can be told apart from an
 * explicit {@code null} (clear).
 */
public record OfferPatch(OfferRequest values, Set<String> present) {

    public static OfferPatch from(JsonNode body, ObjectMapper mapper) {
        if (body == null || !body.isObject()) {
            throw new IllegalArgumentException("Request body must be a JSON object");
        }
        Set<String> present = new HashSet<>();
        body.fieldNames().forEachRemaining(present::add);
        try {
            return new OfferPatch(mapper.treeToValue(body, OfferRequest.class), present);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid offer body: " + e.getOriginalMessage());
        }
    }

    public boolean has(String field) {
        return present.contains(field);
    }

    /** Everything counts as present - for create. */
    public static OfferPatch all(OfferRequest values) {
        return new OfferPatch(values, Set.of("eyebrow", "title", "subtitle", "imageUrl", "imagePublicId", "ctaLabel",
                "targetType", "targetValue", "startsAt", "endsAt", "active", "sortOrder", "originalPrice", "price", "priceLabel",
                "footnote"));
    }
}
