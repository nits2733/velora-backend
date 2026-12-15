package com.velora.backend.repository.booking;

import com.velora.backend.util.LikeEscape;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.RequestType;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.Collection;

/** Filters for the admin's all-bookings list. Every method is a no-op when its argument is empty. */
public final class BookingSpecifications {

    private BookingSpecifications() {
    }

    public static Specification<Booking> hasStatusIn(Collection<BookingStatus> statuses) {
        return (root, query, cb) -> statuses == null || statuses.isEmpty()
                ? null
                : root.get("status").in(statuses);
    }

    public static Specification<Booking> hasRequestType(RequestType requestType) {
        return (root, query, cb) -> requestType == null ? null : cb.equal(root.get("requestType"), requestType);
    }

    /** Matches the category itself or any category under it, so picking a trade also finds its sub-services. */
    public static Specification<Booking> inCategory(Long categoryId) {
        return (root, query, cb) -> {
            if (categoryId == null) {
                return null;
            }
            var category = root.join("category", JoinType.LEFT);
            return cb.or(
                    cb.equal(category.get("id"), categoryId),
                    cb.equal(category.get("parent").get("id"), categoryId));
        };
    }

    public static Specification<Booking> locationContains(String city) {
        return (root, query, cb) -> {
            if (city == null || city.isBlank()) {
                return null;
            }
            String needle = city.trim().toLowerCase();
            return cb.or(cb.equal(cb.lower(root.<String>get("city")), needle),
                    cb.like(cb.lower(root.get("location")), LikeEscape.contains(needle), LikeEscape.ESCAPE));
        };

    }

    /** Back in the pool after the assigned professional declined: awaiting assignment and has a decline on record. */
    public static Specification<Booking> awaitingReassignment() {
        return (root, query, cb) -> {
            var decline = query.subquery(Long.class);
            var d = decline.from(com.velora.backend.entity.booking.BookingAssignmentDecline.class);
            decline.select(d.<Long>get("id")).where(cb.equal(d.get("booking"), root));
            return cb.and(cb.equal(root.get("status"), BookingStatus.PENDING_ASSIGNMENT), cb.exists(decline));
        };
    }

    public static Specification<Booking> isUrgent(Boolean urgent) {

        return (root, query, cb) -> urgent == null ? null : cb.equal(root.get("urgent"), urgent);
    }

    public static Specification<Booking> isAssigned(Boolean assigned) {
        return (root, query, cb) -> assigned == null
                ? null
                : assigned ? cb.isNotNull(root.get("professional")) : cb.isNull(root.get("professional"));
    }

    public static Specification<Booking> forProfessional(Long professionalId) {
        return (root, query, cb) -> professionalId == null
                ? null
                : cb.equal(root.get("professional").get("id"), professionalId);
    }

    public static Specification<Booking> forCustomer(Long customerId) {
        return (root, query, cb) -> customerId == null
                ? null
                : cb.equal(root.get("customer").get("id"), customerId);
    }

    public static Specification<Booking> createdFrom(Instant from) {
        return (root, query, cb) -> from == null ? null : cb.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    /** Exclusive upper bound, so a "to" date of D includes all of D when the caller passes the start of D+1. */
    public static Specification<Booking> createdBefore(Instant to) {
        return (root, query, cb) -> to == null ? null : cb.lessThan(root.get("createdAt"), to);
    }

    /** Free text over the booking id, the customer name and email, the professional name and the booking location (city). */
    public static Specification<Booking> matchesSearch(String search) {
        return (root, query, cb) -> {
            if (search == null || search.isBlank()) {
                return null;
            }
            String text = search.trim();
            String pattern = LikeEscape.contains(text.toLowerCase());
            var customer = root.join("customer", JoinType.LEFT);
            var professional = root.join("professional", JoinType.LEFT);
            Predicate byText = cb.or(
                    cb.like(cb.lower(customer.get("fullName")), pattern, LikeEscape.ESCAPE),
                    cb.like(cb.lower(customer.get("email")), pattern, LikeEscape.ESCAPE),
                    cb.like(cb.lower(professional.get("fullName")), pattern, LikeEscape.ESCAPE),
                    cb.like(cb.lower(root.get("location")), pattern, LikeEscape.ESCAPE));
            if (text.chars().allMatch(Character::isDigit) && text.length() <= 18) {
                return cb.or(byText, cb.equal(root.get("id"), Long.parseLong(text)));
            }
            return byText;
        };
    }
}
