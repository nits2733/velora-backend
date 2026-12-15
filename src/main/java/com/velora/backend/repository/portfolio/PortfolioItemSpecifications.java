package com.velora.backend.repository.portfolio;

import com.velora.backend.util.LikeEscape;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PortfolioItemSpecifications {

    /** "PRT-108", "prt108". */
    private static final Pattern REFERENCE = Pattern.compile("^prt-?(\\d+)$");

    private PortfolioItemSpecifications() {
    }

    public static Specification<PortfolioItem> hasCategory(Long categoryId) {
        return (root, query, cb) -> categoryId == null
                ? null
                : cb.equal(root.get("category").get("id"), categoryId);
    }

    public static Specification<PortfolioItem> hasProfessional(Long professionalId) {
        return (root, query, cb) -> professionalId == null
                ? null
                : cb.equal(root.get("professional").get("id"), professionalId);
    }

    public static Specification<PortfolioItem> hasStatus(PortfolioStatus status) {
        return (root, query, cb) -> status == null ? null : cb.equal(root.get("status"), status);
    }

    /**
     * Items carrying ANY of these style labels, ignoring case. An EXISTS subquery rather than a join, so an item
     * with two matching labels is still one row (no DISTINCT, which would break ORDER BY on joined columns).
     */
    public static Specification<PortfolioItem> hasAnyStyle(Collection<String> styles) {
        return (root, query, cb) -> {
            List<String> wanted = lowered(styles);
            if (wanted.isEmpty()) {
                return null;
            }
            return cb.exists(styleSubquery(root, query, cb, tag -> cb.lower(tag.get("tag")).in(wanted)));
        };
    }

    /**
     * The category itself or anything directly under it, so choosing a room also finds designs filed under its
     * subcategories (categories have at most two levels).
     */
    public static Specification<PortfolioItem> inCategoryFamily(Long categoryId) {
        return (root, query, cb) -> {
            if (categoryId == null) {
                return null;
            }
            var category = root.get("category");
            return cb.or(cb.equal(category.get("id"), categoryId), cb.equal(category.get("parent").get("id"), categoryId));
        };
    }

    /** The category, and its parent if it has one, are both switched on. A hidden category hides its designs. */
    public static Specification<PortfolioItem> inVisibleCategory() {
        return (root, query, cb) -> {
            var category = root.join("category");
            var parent = category.join("parent", jakarta.persistence.criteria.JoinType.LEFT);
            return cb.and(cb.isTrue(category.get("active")), cb.or(cb.isNull(parent.get("id")), cb.isTrue(parent.get("active"))));
        };
    }

    /** Title, description or a style label - what a customer can type into a search box. */
    public static Specification<PortfolioItem> matchesText(String search) {
        return (root, query, cb) -> {
            if (search == null || search.isBlank()) {
                return null;
            }
            String pattern = LikeEscape.contains(search.trim().toLowerCase(Locale.ROOT));
            return cb.or(
                    cb.like(cb.lower(root.get("title")), pattern, LikeEscape.ESCAPE),
                    cb.like(cb.lower(root.get("description")), pattern, LikeEscape.ESCAPE),
                    cb.exists(styleSubquery(root, query, cb, tag -> cb.like(cb.lower(tag.get("tag")), pattern, LikeEscape.ESCAPE))));
        };
    }

    /** Title, description, a style label, or a reference such as {@code PRT-108} / a bare id. */
    public static Specification<PortfolioItem> matchesSearch(String search) {
        return (root, query, cb) -> {
            if (search == null || search.isBlank()) {
                return null;
            }
            String text = search.trim().toLowerCase(Locale.ROOT);
            String pattern = LikeEscape.contains(text);
            Predicate byText = cb.or(
                    cb.like(cb.lower(root.get("title")), pattern, LikeEscape.ESCAPE),
                    cb.like(cb.lower(root.get("description")), pattern, LikeEscape.ESCAPE),
                    cb.exists(styleSubquery(root, query, cb, tag -> cb.like(cb.lower(tag.get("tag")), pattern, LikeEscape.ESCAPE))));

            Matcher reference = REFERENCE.matcher(text);
            String digits = reference.matches() ? reference.group(1)
                    : text.chars().allMatch(Character::isDigit) && text.length() <= 18 ? text : null;
            return digits == null ? byText : cb.or(byText, cb.equal(root.get("id"), Long.parseLong(digits)));
        };
    }

    private static Subquery<Long> styleSubquery(Root<PortfolioItem> root,
                                                jakarta.persistence.criteria.CriteriaQuery<?> query,
                                                jakarta.persistence.criteria.CriteriaBuilder cb,
                                                java.util.function.Function<Root<PortfolioItemStyleTag>, Predicate> condition) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<PortfolioItemStyleTag> tag = sub.from(PortfolioItemStyleTag.class);
        sub.select(tag.get("id")).where(cb.equal(tag.get("portfolioItem"), root), condition.apply(tag));
        return sub;
    }

    private static List<String> lowered(Collection<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    }
}
