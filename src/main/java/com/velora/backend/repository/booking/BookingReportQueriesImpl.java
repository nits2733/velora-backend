package com.velora.backend.repository.booking;

import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.booking.CancelledBy;
import com.velora.backend.entity.booking.CancellationReasonCode;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BookingReportQueriesImpl implements BookingReportQueries {

    @PersistenceContext
    private EntityManager em;

    // ---- bookings created in the window -------------------------------------------------------------

    @Override
    public List<BookingFact> bookingFacts(Instant from, Instant before, Filter filter) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Booking> b = query.from(Booking.class);
        Join<Booking, Category> category = b.join("category", JoinType.LEFT);
        Join<Category, Category> parent = category.join("parent", JoinType.LEFT);
        List<Predicate> where = new ArrayList<>();
        where.add(cb.greaterThanOrEqualTo(b.<Instant>get("createdAt"), from));
        where.add(cb.lessThan(b.<Instant>get("createdAt"), before));
        where.addAll(bookingFilter(cb, b, category, parent, filter));
        query.multiselect(b.get("id"), b.get("customer").get("id"), b.get("createdAt"), b.get("status"),
                b.get("requestType"), b.get("urgent"), category.get("id"), category.get("name"), parent.get("id"),
                parent.get("name"), b.get("city"), b.get("professional").get("id"))
                .where(where.toArray(new Predicate[0]));
        List<BookingFact> facts = new ArrayList<>();
        for (Tuple t : em.createQuery(query).getResultList()) {
            facts.add(new BookingFact(t.get(0, Long.class), t.get(1, Long.class), t.get(2, Instant.class),
                    t.get(3, BookingStatus.class), t.get(4, RequestType.class), Boolean.TRUE.equals(t.get(5, Boolean.class)),
                    t.get(6, Long.class), t.get(7, String.class), t.get(8, Long.class), t.get(9, String.class),
                    t.get(10, String.class), t.get(11, Long.class)));
        }
        return facts;
    }

    @Override
    public List<Milestone> milestones(Instant from, Instant before, Filter filter) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<BookingTimelineEvent> e = query.from(BookingTimelineEvent.class);
        Join<BookingTimelineEvent, Booking> b = e.join("booking");
        Join<Booking, Category> category = b.join("category", JoinType.LEFT);
        Join<Category, Category> parent = category.join("parent", JoinType.LEFT);
        List<Predicate> where = new ArrayList<>();
        where.add(cb.greaterThanOrEqualTo(b.<Instant>get("createdAt"), from));
        where.add(cb.lessThan(b.<Instant>get("createdAt"), before));
        where.addAll(bookingFilter(cb, b, category, parent, filter));
        where.add(cb.or(
                cb.equal(e.get("eventType"), TimelineEventType.ASSIGNED),
                cb.equal(e.get("eventType"), TimelineEventType.COMPLETED),
                cb.and(cb.equal(e.get("eventType"), TimelineEventType.STATUS_CHANGED),
                        cb.equal(e.get("toStatus"), BookingStatus.CONFIRMED))));
        query.multiselect(b.get("id"), e.get("eventType"), e.get("toStatus"), cb.least(e.<Instant>get("createdAt")))
                .where(where.toArray(new Predicate[0]))
                .groupBy(b.get("id"), e.get("eventType"), e.get("toStatus"));
        List<Milestone> out = new ArrayList<>();
        for (Tuple t : em.createQuery(query).getResultList()) {
            out.add(new Milestone(t.get(0, Long.class), t.get(1, TimelineEventType.class),
                    t.get(2, BookingStatus.class), t.get(3, Instant.class)));
        }
        return out;
    }

    // ---- events in the window -----------------------------------------------------------------------

    @Override
    public List<EventFact> eventFacts(Collection<TimelineEventType> types, Instant from, Instant before, Filter filter) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<BookingTimelineEvent> e = query.from(BookingTimelineEvent.class);
        Join<BookingTimelineEvent, Booking> b = e.join("booking");
        Join<Booking, Category> category = b.join("category", JoinType.LEFT);
        Join<Category, Category> parent = category.join("parent", JoinType.LEFT);
        List<Predicate> where = new ArrayList<>();
        where.add(e.get("eventType").in(types));
        where.add(cb.greaterThanOrEqualTo(e.<Instant>get("createdAt"), from));
        where.add(cb.lessThan(e.<Instant>get("createdAt"), before));
        where.addAll(bookingFilter(cb, b, category, parent, filter));
        query.multiselect(b.get("id"), e.get("eventType"), e.get("toStatus"), e.get("createdAt"),
                b.get("cancellationReasonCode"), b.get("cancelledBy")).where(where.toArray(new Predicate[0]));
        List<EventFact> out = new ArrayList<>();
        for (Tuple t : em.createQuery(query).getResultList()) {
            out.add(new EventFact(t.get(0, Long.class), t.get(1, TimelineEventType.class), t.get(2, BookingStatus.class),
                    t.get(3, Instant.class), t.get(4, CancellationReasonCode.class), t.get(5, CancelledBy.class)));
        }
        return out;
    }

    // ---- quotations sent in the window --------------------------------------------------------------

    @Override
    public List<QuotationFact> quotationFacts(Instant from, Instant before, Filter filter) {
        CriteriaBuilder cb = em.getCriteriaBuilder();

        // when each booking's quotation was (last) sent inside the window
        CriteriaQuery<Tuple> sentQuery = cb.createTupleQuery();
        Root<BookingTimelineEvent> sent = sentQuery.from(BookingTimelineEvent.class);
        Join<BookingTimelineEvent, Booking> sb = sent.join("booking");
        Join<Booking, Category> sc = sb.join("category", JoinType.LEFT);
        Join<Category, Category> sp = sc.join("parent", JoinType.LEFT);
        List<Predicate> sentWhere = new ArrayList<>();
        sentWhere.add(cb.equal(sent.get("eventType"), TimelineEventType.QUOTATION_SENT));
        sentWhere.add(cb.greaterThanOrEqualTo(sent.<Instant>get("createdAt"), from));
        sentWhere.add(cb.lessThan(sent.<Instant>get("createdAt"), before));
        sentWhere.addAll(bookingFilter(cb, sb, sc, sp, filter));
        sentQuery.multiselect(sb.get("id"), cb.greatest(sent.<Instant>get("createdAt")))
                .where(sentWhere.toArray(new Predicate[0])).groupBy(sb.get("id"));
        Map<Long, Instant> sentAt = new HashMap<>();
        for (Tuple t : em.createQuery(sentQuery).getResultList()) {
            sentAt.put(t.get(0, Long.class), t.get(1, Instant.class));
        }
        if (sentAt.isEmpty()) {
            return List.of();
        }

        // the quotations themselves, for the bookings that had one sent in the window
        CriteriaQuery<Tuple> quotationQuery = cb.createTupleQuery();
        Root<Quotation> q = quotationQuery.from(Quotation.class);
        Subquery<Long> sentInWindow = sentInWindow(cb, quotationQuery, q.get("booking"), from, before);
        quotationQuery.multiselect(q.get("booking").get("id"), q.get("status"), q.get("totalAmount"), q.get("validUntil"),
                q.get("viewedAt")).where(cb.exists(sentInWindow));

        CriteriaQuery<Tuple> decisionQuery = cb.createTupleQuery();
        Root<BookingTimelineEvent> d = decisionQuery.from(BookingTimelineEvent.class);
        Subquery<Long> decisionSent = sentInWindow(cb, decisionQuery, d.get("booking"), from, before);
        decisionQuery.multiselect(d.get("booking").get("id"), cb.greatest(d.<Instant>get("createdAt")))
                .where(d.get("eventType").in(TimelineEventType.QUOTATION_ACCEPTED, TimelineEventType.QUOTATION_REJECTED),
                        cb.exists(decisionSent))
                .groupBy(d.get("booking").get("id"));
        Map<Long, Instant> decidedAt = new HashMap<>();
        for (Tuple t : em.createQuery(decisionQuery).getResultList()) {
            decidedAt.put(t.get(0, Long.class), t.get(1, Instant.class));
        }

        List<QuotationFact> out = new ArrayList<>();
        for (Tuple t : em.createQuery(quotationQuery).getResultList()) {
            Long bookingId = t.get(0, Long.class);
            if (!sentAt.containsKey(bookingId)) {
                continue;                               // sent in the window, but filtered out by the booking filter
            }
            out.add(new QuotationFact(bookingId, t.get(1, QuotationStatus.class), t.get(2, BigDecimal.class),
                    t.get(3, Instant.class), t.get(4, Instant.class), sentAt.get(bookingId), decidedAt.get(bookingId)));
        }
        return out;
    }

    private Subquery<Long> sentInWindow(CriteriaBuilder cb, CriteriaQuery<?> outer, Path<Booking> booking,
                                        Instant from, Instant before) {
        Subquery<Long> sub = outer.subquery(Long.class);
        Root<BookingTimelineEvent> s = sub.from(BookingTimelineEvent.class);
        sub.select(s.<Long>get("id")).where(
                cb.equal(s.get("booking"), booking),
                cb.equal(s.get("eventType"), TimelineEventType.QUOTATION_SENT),
                cb.greaterThanOrEqualTo(s.<Instant>get("createdAt"), from),
                cb.lessThan(s.<Instant>get("createdAt"), before));
        return sub;
    }

    // ---- customers, jobs -----------------------------------------------------------------------------

    @Override
    public Set<Long> customerIdsBefore(Instant before) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<Booking> b = query.from(Booking.class);
        query.select(b.<Long>get("customer").get("id")).distinct(true).where(cb.lessThan(b.<Instant>get("createdAt"), before));
        return new HashSet<>(em.createQuery(query).getResultList());
    }

    @Override
    public List<JobCount> jobCounts(Instant from, Instant before, Filter filter) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<BookingTimelineEvent> e = query.from(BookingTimelineEvent.class);
        Join<BookingTimelineEvent, Booking> b = e.join("booking");
        Join<Booking, Category> category = b.join("category", JoinType.LEFT);
        Join<Category, Category> parent = category.join("parent", JoinType.LEFT);
        List<Predicate> where = new ArrayList<>();
        where.add(e.get("eventType").in(TimelineEventType.ASSIGNED, TimelineEventType.COMPLETED));
        where.add(cb.greaterThanOrEqualTo(e.<Instant>get("createdAt"), from));
        where.add(cb.lessThan(e.<Instant>get("createdAt"), before));
        where.add(cb.isNotNull(b.get("professional")));
        where.addAll(bookingFilter(cb, b, category, parent, filter));
        query.multiselect(b.get("professional").get("id"), category.get("id"), category.get("name"), parent.get("id"),
                parent.get("name"), e.get("eventType"), cb.countDistinct(b.get("id")))
                .where(where.toArray(new Predicate[0]))
                .groupBy(b.get("professional").get("id"), category.get("id"), category.get("name"), parent.get("id"),
                        parent.get("name"), e.get("eventType"));
        List<JobCount> out = new ArrayList<>();
        for (Tuple t : em.createQuery(query).getResultList()) {
            out.add(new JobCount(t.get(0, Long.class), t.get(1, Long.class), t.get(2, String.class), t.get(3, Long.class),
                    t.get(4, String.class), t.get(5, TimelineEventType.class), t.get(6, Long.class)));
        }
        return out;
    }

    // ---- shared ---------------------------------------------------------------------------------------

    private List<Predicate> bookingFilter(CriteriaBuilder cb, From<?, Booking> b, Join<Booking, Category> category,
                                          Join<Category, Category> parent, Filter filter) {
        List<Predicate> out = new ArrayList<>();
        if (filter == null) {
            return out;
        }
        if (filter.categoryId() != null) {
            out.add(cb.or(cb.equal(category.get("id"), filter.categoryId()), cb.equal(parent.get("id"), filter.categoryId())));
        }
        if (filter.city() != null && !filter.city().isBlank()) {
            String city = filter.city().trim();
            out.add("unknown".equalsIgnoreCase(city) ? cb.isNull(b.get("city"))
                    : cb.equal(cb.lower(b.<String>get("city")), city.toLowerCase()));
        }
        if (filter.requestType() != null) {
            out.add(cb.equal(b.get("requestType"), filter.requestType()));
        }
        return out;
    }
}
