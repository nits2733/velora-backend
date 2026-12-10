package com.velora.backend.repository.review;

import com.velora.backend.entity.review.Review;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ReviewStatsImpl implements ReviewStats {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Map<Integer, Long> countByRating(Instant from, Instant before) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Object[]> query = cb.createQuery(Object[].class);
        Root<Review> review = query.from(Review.class);
        List<Predicate> where = new ArrayList<>();
        if (from != null) {
            where.add(cb.greaterThanOrEqualTo(review.<Instant>get("createdAt"), from));
        }
        if (before != null) {
            where.add(cb.lessThan(review.<Instant>get("createdAt"), before));
        }
        query.multiselect(review.get("rating"), cb.count(review)).where(where.toArray(new Predicate[0]))
                .groupBy(review.get("rating"));
        Map<Integer, Long> counts = new HashMap<>();
        for (Object[] row : em.createQuery(query).getResultList()) {
            counts.put(((Number) row[0]).intValue(), (Long) row[1]);
        }
        return counts;
    }
}
