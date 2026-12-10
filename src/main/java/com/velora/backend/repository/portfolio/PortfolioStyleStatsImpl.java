package com.velora.backend.repository.portfolio;

import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PortfolioStyleStatsImpl implements PortfolioStyleStats {

    @PersistenceContext
    private EntityManager em;

    /** One distinct spelling of a label: how many designs use it and the newest one that does. */
    private record Spelling(String tag, long count, long newestItemId) {
    }

    /**
     * The database groups by (lower-case label, spelling), so the result has one row per distinct spelling - not
     * one per design. Merging spellings of the same label is then trivial: counts add up and the label is shown as
     * the newest design spells it (the same rule the in-memory implementation used, independent of DB collation).
     */
    @Override
    public List<StyleTagCount> countVisibleStyleTags() {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Object[]> query = cb.createQuery(Object[].class);
        Root<PortfolioItemStyleTag> tag = query.from(PortfolioItemStyleTag.class);
        Join<?, ?> item = tag.join("portfolioItem");
        Join<?, ?> category = item.join("category");
        Join<?, ?> parent = category.join("parent", JoinType.LEFT);

        Expression<String> key = cb.lower(tag.get("tag"));
        query.multiselect(key, tag.<String>get("tag"), cb.count(tag), cb.max(item.<Long>get("id")))
                .where(cb.equal(item.get("status"), PortfolioStatus.ACTIVE),
                        cb.isTrue(category.get("active")),
                        cb.or(cb.isNull(parent.get("id")), cb.isTrue(parent.get("active"))))
                .groupBy(key, tag.get("tag"));

        Map<String, long[]> counts = new HashMap<>();
        Map<String, Spelling> shown = new HashMap<>();
        for (Object[] row : em.createQuery(query).getResultList()) {
            String k = ((String) row[0]).toLowerCase(Locale.ROOT);
            long count = (Long) row[2];
            long newest = ((Number) row[3]).longValue();
            counts.computeIfAbsent(k, x -> new long[1])[0] += count;
            shown.merge(k, new Spelling((String) row[1], count, newest),
                    (a, b) -> b.newestItemId() > a.newestItemId() ? b : a);
        }
        return counts.entrySet().stream()
                .map(e -> new StyleTagCount(shown.get(e.getKey()).tag(), e.getValue()[0]))
                .sorted(Comparator.comparingLong(StyleTagCount::count).reversed()
                        .thenComparing(s -> s.tag().toLowerCase(Locale.ROOT)))
                .toList();
    }
}
