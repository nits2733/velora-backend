package com.velora.backend.repository.review;

import com.velora.backend.config.JpaAuditingConfig;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.review.Review;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(JpaAuditingConfig.class)
class ReviewQueriesJpaTest {

    @Autowired private TestEntityManager em;
    @Autowired private ReviewRepository repository;

    private User customer;
    private User pro;
    private Review r5;
    private Review r2;

    private User user(String email, String name, Role role) {
        return em.persist(User.builder().email(email).passwordHash("x").fullName(name).role(role).build());
    }

    private Review review(int rating, String comment, String when) {
        Booking b = em.persist(Booking.builder().customer(customer).professional(pro).requestType(RequestType.INDIVIDUAL_SERVICE)
                .scheduledAt(Instant.now()).status(BookingStatus.COMPLETED).build());
        Review r = em.persist(Review.builder().booking(b).customer(customer).professional(pro).rating(rating)
                .comment(comment).build());
        em.flush();
        em.getEntityManager().createQuery("update Review r set r.createdAt = :t where r.id = :id")
                .setParameter("t", Instant.parse(when)).setParameter("id", r.getId()).executeUpdate();
        return r;
    }

    @BeforeEach
    void data() {
        customer = user("c@x.com", "Rohan Deshmukh", Role.CUSTOMER);
        pro = user("p@x.com", "Vikram Mehta", Role.PROFESSIONAL);
        r5 = review(5, "Brilliant work", "2026-12-05T10:00:00Z");
        r2 = review(2, "Showed up late", "2026-11-20T10:00:00Z");
        review(3, "100% fine_ok", "2026-12-08T10:00:00Z");
        em.clear();
    }

    private long count(Specification<Review> spec) {
        return repository.findAll(spec, PageRequest.of(0, 50, Sort.by("id"))).getTotalElements();
    }

    @Test
    void filtersByRatingAndMaxRating() {
        assertThat(count(ReviewSpecifications.hasRating(5))).isEqualTo(1);
        assertThat(count(ReviewSpecifications.ratingAtMost(3))).isEqualTo(2);
        assertThat(count(Specification.where(null))).isEqualTo(3);
    }

    @Test
    void filtersByPeopleAndDateWindow() {
        assertThat(count(ReviewSpecifications.byProfessional(pro.getId()))).isEqualTo(3);
        assertThat(count(ReviewSpecifications.byCustomer(pro.getId()))).isZero();
        assertThat(count(ReviewSpecifications.createdBetween(Instant.parse("2026-12-01T00:00:00Z"), null))).isEqualTo(2);
        assertThat(count(ReviewSpecifications.createdBetween(
                Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z")))).isEqualTo(1);
    }

    @Test
    void searchMatchesCommentNamesAndBookingRefAndEscapesWildcards() {
        assertThat(count(ReviewSpecifications.matchesSearch("late"))).isEqualTo(1);
        assertThat(count(ReviewSpecifications.matchesSearch("vikram"))).isEqualTo(3);
        assertThat(count(ReviewSpecifications.matchesSearch("deshmukh"))).isEqualTo(3);
        assertThat(count(ReviewSpecifications.matchesSearch("GRV-" + r5.getBooking().getId()))).isEqualTo(1);
        assertThat(count(ReviewSpecifications.matchesSearch(String.valueOf(r2.getBooking().getId())))).isGreaterThanOrEqualTo(1);
        assertThat(count(ReviewSpecifications.matchesSearch("%"))).isEqualTo(1);   // literal %, not wildcard
        assertThat(count(ReviewSpecifications.matchesSearch("_"))).isEqualTo(1);
    }

    @Test
    void listLoadsRelationsAndSortsWithTieBreak() {
        var page = repository.findAll(Specification.where(null), PageRequest.of(0, 2,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));
        assertThat(page.getContent()).extracting(Review::getRating).containsExactly(3, 5);
        assertThat(page.getContent().get(0).getProfessional().getFullName()).isEqualTo("Vikram Mehta");
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void countByRatingGroupsWithinHalfOpenWindow() {
        assertThat(repository.countByRating(null, null)).isEqualTo(Map.of(5, 1L, 2, 1L, 3, 1L));
        assertThat(repository.countByRating(Instant.parse("2026-12-01T00:00:00Z"), null)).isEqualTo(Map.of(5, 1L, 3, 1L));
        assertThat(repository.countByRating(Instant.parse("2026-12-05T10:00:00Z"), Instant.parse("2026-12-08T10:00:00Z")))
                .isEqualTo(Map.of(5, 1L));
    }
}
