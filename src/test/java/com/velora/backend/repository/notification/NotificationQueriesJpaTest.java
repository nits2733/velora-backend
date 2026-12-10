package com.velora.backend.repository.notification;

import com.velora.backend.config.JpaAuditingConfig;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingAssignmentDecline;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.notification.Notification;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.booking.BookingAssignmentDeclineRepository;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.booking.BookingSpecifications;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(JpaAuditingConfig.class)
class NotificationQueriesJpaTest {

    @Autowired private TestEntityManager em;
    @Autowired private NotificationRepository notifications;
    @Autowired private BookingRepository bookings;
    @Autowired private BookingAssignmentDeclineRepository declines;

    private User admin;
    private User other;
    private Booking urgentWaiting;
    private Booking normalAssigned;
    private Booking declined;

    private User user(String email, Role role) {
        return em.persist(User.builder().email(email).passwordHash("x").fullName(email).role(role).build());
    }

    private Booking booking(User customer, User pro, BookingStatus status, boolean urgent, Category category) {
        return em.persist(Booking.builder().customer(customer).professional(pro).category(category)
                .requestType(RequestType.INDIVIDUAL_SERVICE).status(status).urgent(urgent)
                .scheduledAt(Instant.now()).build());
    }

    private Notification note(User to, NotificationType type, Booking b, boolean read) {
        return em.persist(Notification.builder().recipient(to).type(type).title("t").body("b")
                .relatedBookingId(b == null ? null : b.getId()).read(read).build());
    }

    @BeforeEach
    void data() {
        admin = user("admin@x.com", Role.ADMIN);
        other = user("other@x.com", Role.ADMIN);
        User customer = user("c@x.com", Role.CUSTOMER);
        User pro = user("p@x.com", Role.PROFESSIONAL);
        Category plumbing = em.persist(Category.builder().name("Plumbing").serviceGroup(ServiceGroup.INDIVIDUAL_SERVICE).build());
        urgentWaiting = booking(customer, null, BookingStatus.PENDING_ASSIGNMENT, true, plumbing);
        normalAssigned = booking(customer, pro, BookingStatus.PENDING, false, plumbing);
        declined = booking(customer, null, BookingStatus.PENDING_ASSIGNMENT, false, plumbing);
        em.persist(BookingAssignmentDecline.builder().booking(declined).professional(pro).recordedBy(admin).reason("far").build());
        note(admin, NotificationType.BOOKING_NEW_REQUEST, urgentWaiting, false);
        note(admin, NotificationType.BOOKING_NEW_REQUEST, normalAssigned, true);
        note(admin, NotificationType.ASSIGNMENT_DECLINED, declined, false);
        note(admin, NotificationType.BOOKING_CANCELLED, normalAssigned, false);
        note(admin, NotificationType.PROFESSIONAL_SIGNUP, null, false);
        note(other, NotificationType.BOOKING_NEW_REQUEST, urgentWaiting, false);
        em.flush();
        em.clear();
    }

    private long count(Specification<Notification> extra) {
        return notifications.count(Specification.where(NotificationSpecifications.forRecipient(admin.getId())).and(extra));
    }

    @Test
    void filtersByTypeUnreadAndUrgentForOneRecipient() {
        assertThat(count(null)).isEqualTo(5);
        assertThat(count(NotificationSpecifications.ofTypes(List.of(NotificationType.BOOKING_NEW_REQUEST)))).isEqualTo(2);
        assertThat(count(NotificationSpecifications.ofTypes(List.of(NotificationType.BOOKING_NEW_REQUEST,
                NotificationType.ASSIGNMENT_DECLINED)))).isEqualTo(3);
        assertThat(count(NotificationSpecifications.unreadOnly(true))).isEqualTo(4);
        assertThat(count(NotificationSpecifications.aboutUrgentBooking(true))).isEqualTo(1);   // only the urgent booking's alert
        assertThat(count(NotificationSpecifications.aboutUrgentBooking(false))).isEqualTo(5);
        assertThat(count(NotificationSpecifications.createdBetween(Instant.now().minusSeconds(3600), Instant.now().plusSeconds(3600))))
                .isEqualTo(5);
        assertThat(count(NotificationSpecifications.createdBetween(Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200))))
                .isZero();
    }

    @Test
    void bookingsAwaitingReassignmentAreOnlyThoseWithADeclineOnRecord() {
        assertThat(bookings.count(BookingSpecifications.awaitingReassignment())).isEqualTo(1);
        assertThat(bookings.countByUrgentTrueAndStatus(BookingStatus.PENDING_ASSIGNMENT)).isEqualTo(1);
        assertThat(bookings.countByUrgentTrueAndStatusAndCreatedAtBefore(BookingStatus.PENDING_ASSIGNMENT,
                Instant.now().plusSeconds(60))).isEqualTo(1);
        assertThat(bookings.countByUrgentTrueAndStatusAndCreatedAtBefore(BookingStatus.PENDING_ASSIGNMENT,
                Instant.now().minusSeconds(3600))).isZero();
    }

    @Test
    void feedRowsLoadTheirCategoryAndDeclineHistoryLoadsPeople() {
        var rows = bookings.findWithCategoryByIdIn(List.of(urgentWaiting.getId(), declined.getId()));
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getCategory().getName()).isEqualTo("Plumbing");
        var history = declines.findByBookingIdOrderByCreatedAtDesc(declined.getId());
        assertThat(history).hasSize(1);
        assertThat(history.get(0).getProfessional().getEmail()).isEqualTo("p@x.com");
        assertThat(history.get(0).getRecordedBy().getEmail()).isEqualTo("admin@x.com");
    }
}
