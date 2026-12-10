package com.velora.backend.repository.booking;

import com.velora.backend.config.JpaAuditingConfig;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.booking.CancellationReasonCode;
import com.velora.backend.entity.booking.CancelledBy;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.booking.BookingReportQueries.BookingFact;
import com.velora.backend.repository.booking.BookingReportQueries.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The report read queries against a real (H2) schema: windows, filters, grouping, nullable joins. */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(JpaAuditingConfig.class)
class BookingReportQueriesJpaTest {

    private static final Instant FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant BEFORE = Instant.parse("2026-12-11T00:00:00Z");

    @Autowired private TestEntityManager em;
    @Autowired private BookingRepository bookings;

    private User customerA;
    private User customerB;
    private User pro;
    private Category painting;
    private Category wall;
    private Category plumbing;
    private Booking b1;   // painting/wall, Pune, urgent, completed, quotation accepted
    private Booking b2;   // plumbing, Mumbai, cancelled by admin
    private Booking b3;   // no category, no city, no professional, full-home
    private Booking old;  // before the window

    private User user(String email, Role role) {
        return em.persist(User.builder().email(email).passwordHash("x").fullName(email).role(role).build());
    }

    private Booking booking(User customer, User professional, Category category, RequestType type, String city,
                            boolean urgent, BookingStatus status, String createdAt) {
        Booking b = em.persist(Booking.builder().customer(customer).professional(professional).category(category)
                .requestType(type).city(city).urgent(urgent).status(status).scheduledAt(Instant.now()).build());
        em.flush();
        em.getEntityManager().createQuery("update Booking b set b.createdAt = :t where b.id = :id")
                .setParameter("t", Instant.parse(createdAt)).setParameter("id", b.getId()).executeUpdate();
        return b;
    }

    private void event(Booking b, TimelineEventType type, BookingStatus to, String at) {
        BookingTimelineEvent e = em.persist(BookingTimelineEvent.builder().booking(b).eventType(type).toStatus(to).note("n").build());
        em.flush();
        em.getEntityManager().createQuery("update BookingTimelineEvent e set e.createdAt = :t where e.id = :id")
                .setParameter("t", Instant.parse(at)).setParameter("id", e.getId()).executeUpdate();
    }

    @BeforeEach
    void data() {
        customerA = user("a@x.com", Role.CUSTOMER);
        customerB = user("b@x.com", Role.CUSTOMER);
        pro = user("p@x.com", Role.PROFESSIONAL);
        painting = em.persist(Category.builder().name("Painting").serviceGroup(ServiceGroup.INDIVIDUAL_SERVICE).build());
        wall = em.persist(Category.builder().name("Wall painting").serviceGroup(ServiceGroup.INDIVIDUAL_SERVICE).parent(painting).build());
        plumbing = em.persist(Category.builder().name("Plumbing").serviceGroup(ServiceGroup.INDIVIDUAL_SERVICE).build());

        old = booking(customerA, null, plumbing, RequestType.INDIVIDUAL_SERVICE, "Pune", false, BookingStatus.COMPLETED, "2026-10-01T10:00:00Z");
        b1 = booking(customerA, pro, wall, RequestType.INDIVIDUAL_SERVICE, "Pune", true, BookingStatus.COMPLETED, "2026-12-02T10:00:00Z");
        b2 = booking(customerB, pro, plumbing, RequestType.INDIVIDUAL_SERVICE, "Mumbai", false, BookingStatus.CANCELLED, "2026-12-03T10:00:00Z");
        b3 = booking(customerB, null, null, RequestType.FULL_HOME_PROJECT, null, false, BookingStatus.PENDING_ASSIGNMENT, "2026-12-04T10:00:00Z");

        event(b1, TimelineEventType.ASSIGNED, BookingStatus.PENDING, "2026-12-02T10:30:00Z");
        event(b1, TimelineEventType.ASSIGNED, BookingStatus.PENDING, "2026-12-02T12:00:00Z");     // a later reassignment
        event(b1, TimelineEventType.STATUS_CHANGED, BookingStatus.CONFIRMED, "2026-12-02T14:00:00Z");
        event(b1, TimelineEventType.COMPLETED, BookingStatus.COMPLETED, "2026-12-05T10:00:00Z");
        event(b1, TimelineEventType.QUOTATION_SENT, BookingStatus.PENDING, "2026-12-03T09:00:00Z");
        event(b1, TimelineEventType.QUOTATION_ACCEPTED, BookingStatus.PENDING, "2026-12-14T09:00:00Z");   // after the window, still counts
        event(b2, TimelineEventType.ASSIGNED, BookingStatus.PENDING, "2026-12-03T11:00:00Z");
        event(b2, TimelineEventType.CANCELLED, BookingStatus.CANCELLED, "2026-12-06T10:00:00Z");
        b2.setCancellationReasonCode(CancellationReasonCode.PRICE_MISMATCH);
        b2.setCancelledBy(CancelledBy.ADMIN);
        em.persist(Quotation.builder().booking(b1).status(QuotationStatus.ACCEPTED).totalAmount(new BigDecimal("1500.00")).build());
        em.flush();
        em.clear();
    }

    @Test
    void bookingFactsAreCutToTheWindowAndCarryTheNullableJoins() {
        List<BookingFact> facts = bookings.bookingFacts(FROM, BEFORE, Filter.none());

        assertThat(facts).extracting(BookingFact::id).containsExactlyInAnyOrder(b1.getId(), b2.getId(), b3.getId());
        BookingFact f1 = facts.stream().filter(f -> f.id().equals(b1.getId())).findFirst().orElseThrow();
        assertThat(f1.categoryName()).isEqualTo("Wall painting");
        assertThat(f1.parentName()).isEqualTo("Painting");
        assertThat(f1.urgent()).isTrue();
        assertThat(f1.city()).isEqualTo("Pune");
        assertThat(f1.professionalId()).isEqualTo(pro.getId());
        BookingFact f3 = facts.stream().filter(f -> f.id().equals(b3.getId())).findFirst().orElseThrow();
        assertThat(f3.categoryId()).isNull();                      // kept: left joins, not dropped
        assertThat(f3.city()).isNull();
        assertThat(f3.professionalId()).isNull();
    }

    @Test
    void filtersByCategoryWithRollupCityUnknownAndType() {
        assertThat(bookings.bookingFacts(FROM, BEFORE, new Filter(painting.getId(), null, null))).extracting(BookingFact::id)
                .containsExactly(b1.getId());                                                         // the parent includes its child
        assertThat(bookings.bookingFacts(FROM, BEFORE, new Filter(wall.getId(), null, null))).hasSize(1);
        assertThat(bookings.bookingFacts(FROM, BEFORE, new Filter(null, "pune", null))).hasSize(1);   // case-insensitive
        assertThat(bookings.bookingFacts(FROM, BEFORE, new Filter(null, "Unknown", null))).extracting(BookingFact::id)
                .containsExactly(b3.getId());
        assertThat(bookings.bookingFacts(FROM, BEFORE, new Filter(null, null, RequestType.FULL_HOME_PROJECT))).hasSize(1);
    }

    @Test
    void milestonesGiveTheFirstTimeOfEachStageForTheCohort() {
        var milestones = bookings.milestones(FROM, BEFORE, Filter.none());

        var assigned = milestones.stream().filter(m -> m.type() == TimelineEventType.ASSIGNED && m.bookingId().equals(b1.getId())).toList();
        assertThat(assigned).hasSize(1);                                                  // grouped, not one row per reassignment
        assertThat(assigned.get(0).firstAt()).isEqualTo(Instant.parse("2026-12-02T10:30:00Z"));
        assertThat(milestones).anyMatch(m -> m.toStatus() == BookingStatus.CONFIRMED && m.bookingId().equals(b1.getId()));
        assertThat(milestones).anyMatch(m -> m.type() == TimelineEventType.COMPLETED && m.bookingId().equals(b1.getId()));
        assertThat(milestones).noneMatch(m -> m.bookingId().equals(old.getId()));       // created before the window
        assertThat(milestones).noneMatch(m -> m.type() == TimelineEventType.QUOTATION_SENT);
    }

    @Test
    void eventFactsCarryTheCancellationCodeAndAreCutByEventTime() {
        var cancelled = bookings.eventFacts(List.of(TimelineEventType.CANCELLED), FROM, BEFORE, Filter.none());

        assertThat(cancelled).hasSize(1);
        assertThat(cancelled.get(0).reasonCode()).isEqualTo(CancellationReasonCode.PRICE_MISMATCH);
        assertThat(cancelled.get(0).cancelledBy()).isEqualTo(CancelledBy.ADMIN);
        assertThat(bookings.eventFacts(List.of(TimelineEventType.CANCELLED), BEFORE, BEFORE.plusSeconds(86400), Filter.none())).isEmpty();
        assertThat(bookings.eventFacts(List.of(TimelineEventType.CANCELLED), FROM, BEFORE, new Filter(null, "Pune", null))).isEmpty();
    }

    @Test
    void quotationFactsAreWindowedBySendTimeAndFindTheLaterDecision() {
        var sent = bookings.quotationFacts(FROM, BEFORE, Filter.none());

        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).status()).isEqualTo(QuotationStatus.ACCEPTED);
        assertThat(sent.get(0).amount()).isEqualByComparingTo("1500.00");
        assertThat(sent.get(0).sentAt()).isEqualTo(Instant.parse("2026-12-03T09:00:00Z"));
        assertThat(sent.get(0).decidedAt()).isEqualTo(Instant.parse("2026-12-14T09:00:00Z"));    // decided after the window
        assertThat(bookings.quotationFacts(BEFORE, BEFORE.plusSeconds(86400), Filter.none())).isEmpty();
        assertThat(bookings.quotationFacts(FROM, BEFORE, new Filter(null, "Mumbai", null))).isEmpty();
    }

    @Test
    void customersBeforeAndJobCounts() {
        assertThat(bookings.customerIdsBefore(FROM)).containsExactly(customerA.getId());

        var jobs = bookings.jobCounts(FROM, BEFORE, Filter.none());
        assertThat(jobs).allMatch(j -> j.professionalId().equals(pro.getId()));                     // unassigned bookings are skipped
        var assignedPainting = jobs.stream().filter(j -> j.type() == TimelineEventType.ASSIGNED && "Painting".equals(j.parentName())).findFirst().orElseThrow();
        assertThat(assignedPainting.count()).isEqualTo(1);                                          // two ASSIGNED events, one booking
        assertThat(jobs).anyMatch(j -> j.type() == TimelineEventType.COMPLETED && "Wall painting".equals(j.categoryName()));
        assertThat(bookings.jobCounts(FROM, BEFORE, new Filter(plumbing.getId(), null, null)))
                .noneMatch(j -> "Wall painting".equals(j.categoryName()));
    }
}
