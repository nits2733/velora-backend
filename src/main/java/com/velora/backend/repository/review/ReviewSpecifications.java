package com.velora.backend.repository.review;

import com.velora.backend.entity.review.Review;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Filters for the admin review list. Every method returns null-safe "no restriction" when its input is empty. */
public final class ReviewSpecifications {

    private static final Pattern BOOKING_REF = Pattern.compile("^grv-?(\\d+)$");
    private static final Pattern BARE_ID = Pattern.compile("^\\d+$");

    private ReviewSpecifications() {
    }

    public static Specification<Review> hasRating(Integer rating) {
        return (root, query, cb) -> rating == null ? null : cb.equal(root.get("rating"), rating);
    }

    public static Specification<Review> ratingAtMost(Integer max) {
        return (root, query, cb) -> max == null ? null : cb.lessThanOrEqualTo(root.<Integer>get("rating"), max);
    }

    public static Specification<Review> byProfessional(Long professionalId) {
        return (root, query, cb) -> professionalId == null ? null : cb.equal(root.get("professional").get("id"), professionalId);
    }

    public static Specification<Review> byCustomer(Long customerId) {
        return (root, query, cb) -> customerId == null ? null : cb.equal(root.get("customer").get("id"), customerId);
    }

    /** Created in {@code [from, before)}. */
    public static Specification<Review> createdBetween(Instant from, Instant before) {
        return (root, query, cb) -> {
            var parts = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (from != null) {
                parts.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), from));
            }
            if (before != null) {
                parts.add(cb.lessThan(root.<Instant>get("createdAt"), before));
            }
            return parts.isEmpty() ? null : cb.and(parts.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }

    /** The comment, the professional's or customer's name, or a booking reference ("GRV-2028", "grv2028", "2028"). */
    public static Specification<Review> matchesSearch(String search) {
        return (root, query, cb) -> {
            if (search == null || search.isBlank()) {
                return null;
            }
            String needle = search.trim().toLowerCase(Locale.ROOT);
            String pattern = "%" + needle.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            var professional = root.join("professional", JoinType.INNER);
            var customer = root.join("customer", JoinType.INNER);
            var text = cb.or(
                    cb.like(cb.lower(root.<String>get("comment")), pattern, '\\'),
                    cb.like(cb.lower(professional.<String>get("fullName")), pattern, '\\'),
                    cb.like(cb.lower(customer.<String>get("fullName")), pattern, '\\'));
            Matcher ref = BOOKING_REF.matcher(needle);
            if (ref.matches()) {
                return cb.or(text, cb.equal(root.get("booking").get("id"), Long.parseLong(ref.group(1))));
            }
            if (BARE_ID.matcher(needle).matches() && needle.length() <= 18) {
                return cb.or(text, cb.equal(root.get("booking").get("id"), Long.parseLong(needle)));
            }
            return text;
        };
    }
}
