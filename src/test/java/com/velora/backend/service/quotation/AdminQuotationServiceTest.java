package com.velora.backend.service.quotation;

import com.velora.backend.dto.quotation.AdminQuotationFilter;
import com.velora.backend.dto.quotation.AdminQuotationResponse;
import com.velora.backend.dto.quotation.AdminQuotationStatsResponse;
import com.velora.backend.dto.quotation.QuotationDisplayStatus;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationLineItem;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.RateLimitExceededException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.service.notification.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AdminQuotationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

    @Mock private QuotationRepository quotationRepository;
    @Mock private BookingTimelineEventRepository timelineEventRepository;
    @Mock private NotificationService notificationService;

    private AdminQuotationService service;

    private final List<Quotation> quotations = new ArrayList<>();
    private final List<BookingTimelineEvent> events = new ArrayList<>();

    private final User customerA = User.builder().id(1L).fullName("Rohan Deshmukh").role(Role.CUSTOMER).build();
    private final User customerB = User.builder().id(2L).fullName("Meera Krishnan").role(Role.CUSTOMER).build();
    private final User vikram = User.builder().id(10L).fullName("Vikram Mehta").role(Role.PROFESSIONAL).build();
    private final User suresh = User.builder().id(11L).fullName("Suresh Nair").role(Role.PROFESSIONAL).build();

    @BeforeEach
    void setUp() {
        service = new AdminQuotationService(quotationRepository, timelineEventRepository, notificationService);
        lenient().when(quotationRepository.findAllByOrderByIdDesc()).thenReturn(quotations);
        lenient().when(timelineEventRepository.findByEventTypeIn(any())).thenReturn(events);
        vikram.setProfessionalProfile(ProfessionalProfile.builder().user(vikram).specialization("Plumbing")
                .averageRating(new BigDecimal("4.8")).build());
    }

    // --- fixtures -----------------------------------------------------------------------------

    private Quotation quote(long id, long bookingId, User customer, User pro, QuotationStatus status, String total,
                            String createdAt, String validUntil) {
        Booking booking = Booking.builder().id(bookingId).customer(customer).professional(pro)
                .category(Category.builder().id(1L).name("Painting").build()).location("Pune").build();
        Quotation quotation = Quotation.builder().id(id).booking(booking).status(status)
                .totalAmount(new BigDecimal(total)).createdAt(Instant.parse(createdAt))
                .validUntil(validUntil == null ? null : Instant.parse(validUntil)).build();
        quotations.add(quotation);
        lenient().when(quotationRepository.findById(id)).thenReturn(Optional.of(quotation));
        return quotation;
    }

    private void event(long bookingId, TimelineEventType type, String at) {
        events.add(BookingTimelineEvent.builder().booking(Booking.builder().id(bookingId).build())
                .eventType(type).createdAt(Instant.parse(at)).build());
    }

    private static AdminQuotationFilter filter(QuotationDisplayStatus status, boolean unanswered, String search, String sortBy) {
        return new AdminQuotationFilter(status, unanswered, null, search, null, null, null, null, null, null, sortBy, false);
    }

    private List<Long> ids(AdminQuotationFilter filter) {
        return service.list(filter, 0, 50, NOW).content().stream().map(AdminQuotationResponse::id).toList();
    }

    /** The data behind the design: one of each status, an expired one, and two long-unanswered ones. */
    private void screenData() {
        quote(884, 2034, customerA, vikram, QuotationStatus.SENT, "18450", "2026-12-10T00:00:00Z", "2026-12-31T00:00:00Z");
        event(2034, TimelineEventType.QUOTATION_SENT, "2026-12-16T09:00:00Z");   // 4 days ago: unanswered
        quote(881, 2029, customerB, suresh, QuotationStatus.ACCEPTED, "42000", "2026-12-11T00:00:00Z", null);
        event(2029, TimelineEventType.QUOTATION_SENT, "2026-12-17T09:00:00Z");
        event(2029, TimelineEventType.QUOTATION_ACCEPTED, "2026-12-18T09:00:00Z");
        quote(879, 2018, customerB, suresh, QuotationStatus.SENT, "9800", "2026-12-12T00:00:00Z", "2026-12-31T00:00:00Z");
        event(2018, TimelineEventType.QUOTATION_SENT, "2026-12-12T09:00:00Z");   // 8 days: unanswered, longest
        quote(886, 2041, customerA, vikram, QuotationStatus.DRAFT, "12600", "2026-12-19T00:00:00Z", null);
        quote(872, 1998, customerA, suresh, QuotationStatus.REJECTED, "27300", "2026-12-05T00:00:00Z", null);
        event(1998, TimelineEventType.QUOTATION_SENT, "2026-12-06T09:00:00Z");
        event(1998, TimelineEventType.QUOTATION_REJECTED, "2026-12-07T09:00:00Z");
        quote(865, 1984, customerB, vikram, QuotationStatus.SENT, "15200", "2026-12-01T00:00:00Z", "2026-12-10T00:00:00Z");
        event(1984, TimelineEventType.QUOTATION_SENT, "2026-12-02T09:00:00Z");   // past validUntil: expired
    }

    // --- display status and time fields ---------------------------------------------------------

    @Test
    void aSentQuotationPastItsValidUntilReadsAsExpiredButStaysSentInStorage() {
        screenData();

        AdminQuotationResponse expired = service.list(filter(QuotationDisplayStatus.EXPIRED, false, null, null), 0, 50, NOW)
                .content().get(0);

        assertThat(expired.id()).isEqualTo(865);
        assertThat(expired.status()).isEqualTo(QuotationStatus.SENT);
        assertThat(expired.displayStatus()).isEqualTo(QuotationDisplayStatus.EXPIRED);
        assertThat(expired.unanswered()).as("expired ones have their own tab").isFalse();
        assertThat(expired.daysSinceSent()).isEqualTo(18);
    }

    @Test
    void theSentFilterExcludesExpiredOnes() {
        screenData();

        assertThat(ids(filter(QuotationDisplayStatus.SENT, false, null, null))).containsExactlyInAnyOrder(884L, 879L);
    }

    @Test
    void sentRespondedAndDaysWaitingComeFromTheTimeline() {
        screenData();
        quotations.get(0).setViewedAt(Instant.parse("2026-12-17T08:00:00Z"));

        List<AdminQuotationResponse> rows = service.list(filter(null, false, null, null), 0, 50, NOW).content();
        AdminQuotationResponse sent = rows.stream().filter(r -> r.id() == 884).findFirst().orElseThrow();
        AdminQuotationResponse accepted = rows.stream().filter(r -> r.id() == 881).findFirst().orElseThrow();
        AdminQuotationResponse draft = rows.stream().filter(r -> r.id() == 886).findFirst().orElseThrow();

        assertThat(sent.sentAt()).isEqualTo(Instant.parse("2026-12-16T09:00:00Z"));
        assertThat(sent.viewedAt()).isEqualTo(Instant.parse("2026-12-17T08:00:00Z"));
        assertThat(sent.daysSinceSent()).isEqualTo(4);
        assertThat(sent.unanswered()).isTrue();
        assertThat(sent.respondedAt()).isNull();
        assertThat(accepted.respondedAt()).isEqualTo(Instant.parse("2026-12-18T09:00:00Z"));
        assertThat(accepted.daysSinceSent()).as("only waiting quotations have a waiting time").isNull();
        assertThat(draft.sentAt()).isNull();
        assertThat(draft.displayStatus()).isEqualTo(QuotationDisplayStatus.DRAFT);
    }

    @Test
    void rowsAreFlatWithBothPeopleAndTheBookingContext() {
        screenData();

        AdminQuotationResponse row = service.list(filter(null, false, "QT-884", null), 0, 50, NOW).content().get(0);

        assertThat(row.bookingId()).isEqualTo(2034);
        assertThat(row.customerId()).isEqualTo(1);
        assertThat(row.customerName()).isEqualTo("Rohan Deshmukh");
        assertThat(row.professionalId()).isEqualTo(10);
        assertThat(row.professionalName()).isEqualTo("Vikram Mehta");
        assertThat(row.categoryName()).isEqualTo("Painting");
        assertThat(row.location()).isEqualTo("Pune");
        assertThat(row.totalAmount()).isEqualByComparingTo("18450");
        assertThat(row.lineItems()).as("line items are detail-only").isNull();
    }

    // --- filters ----------------------------------------------------------------------------------

    @Test
    void unansweredKeepsOnlyWaitingQuotationsOlderThanTheThreshold() {
        screenData();

        assertThat(ids(filter(null, true, null, null))).containsExactlyInAnyOrder(884L, 879L);
        assertThat(service.list(new AdminQuotationFilter(null, true, 6, null, null, null, null, null, null, null, null, false),
                0, 50, NOW).content()).extracting(AdminQuotationResponse::id).containsExactly(879L);
    }

    @Test
    void searchUnderstandsQuotationBookingRefsBareIdsAndNames() {
        screenData();

        assertThat(ids(filter(null, false, "qt-0884", null))).containsExactly(884L);
        assertThat(ids(filter(null, false, "GRV-2029", null))).containsExactly(881L);
        assertThat(ids(filter(null, false, "1998", null))).containsExactly(872L);
        assertThat(ids(filter(null, false, "krishnan", null))).containsExactlyInAnyOrder(881L, 879L, 865L);
        assertThat(ids(filter(null, false, "vikram", null))).containsExactlyInAnyOrder(884L, 886L, 865L);
        assertThat(ids(filter(null, false, "zzz", null))).isEmpty();
    }

    @Test
    void professionalCustomerAndBookingFiltersAndTheCreatedWindow() {
        screenData();

        assertThat(service.list(new AdminQuotationFilter(null, false, null, null, 11L, null, null, null, null, null, null, false),
                0, 50, NOW).content()).extracting(AdminQuotationResponse::id).containsExactlyInAnyOrder(881L, 879L, 872L);
        assertThat(service.list(new AdminQuotationFilter(null, false, null, null, null, 1L, null, null, null, null, null, false),
                0, 50, NOW).content()).extracting(AdminQuotationResponse::id).containsExactlyInAnyOrder(884L, 886L, 872L);
        assertThat(service.list(new AdminQuotationFilter(null, false, null, null, null, null, 2018L, null, null, null, null, false),
                0, 50, NOW).content()).extracting(AdminQuotationResponse::id).containsExactly(879L);
        assertThat(service.list(new AdminQuotationFilter(null, false, null, null, null, null, null,
                LocalDate.parse("2026-12-10"), LocalDate.parse("2026-12-12"), null, null, false),
                0, 50, NOW).content()).extracting(AdminQuotationResponse::id).containsExactlyInAnyOrder(884L, 881L, 879L);
    }

    // --- sorting ----------------------------------------------------------------------------------

    @Test
    void unansweredFirstPutsTheLongestWaitingAtTheTopThenEverythingElseNewestFirst() {
        screenData();

        // 879 has waited 8 days and 884 four; the other four follow by creation date, newest first.
        assertThat(ids(filter(null, false, null, "unansweredFirst")))
                .containsExactly(879L, 884L, 886L, 881L, 872L, 865L);
    }

    @Test
    void sortsByAmountAscendingAndDescending() {
        screenData();

        List<Long> asc = service.list(new AdminQuotationFilter(null, false, null, null, null, null, null, null, null, null,
                "totalAmount", true), 0, 50, NOW).content().stream().map(AdminQuotationResponse::id).toList();
        List<Long> desc = ids(filter(null, false, null, "totalAmount"));

        assertThat(asc).containsExactly(879L, 886L, 865L, 884L, 872L, 881L);
        assertThat(desc).containsExactly(881L, 872L, 884L, 865L, 886L, 879L);
    }

    // --- stats ---------------------------------------------------------------------------------------

    @Test
    void statsCoverOfferedQuotationsAcceptanceAndUnansweredAndTheTabCounts() {
        screenData();

        AdminQuotationStatsResponse stats = service.stats("UTC", null, null, null, NOW);

        // Offered = everything except the draft: 18450 + 42000 + 9800 + 27300 + 15200.
        assertThat(stats.quotationCount()).isEqualTo(5);
        assertThat(stats.totalQuotedValue()).isEqualByComparingTo("112750");
        assertThat(stats.avgQuotationValue()).isEqualByComparingTo("22550");
        // 1 accepted of (1 accepted + 1 rejected + 1 expired); the two still-waiting ones do not count.
        assertThat(stats.acceptanceRate()).isEqualByComparingTo("33.3");
        assertThat(stats.acceptanceRatePrev()).as("no window, no previous period").isNull();
        assertThat(stats.unansweredCount()).isEqualTo(2);
        assertThat(stats.unansweredDays()).isEqualTo(3);
        assertThat(stats.byStatus()).containsEntry(QuotationDisplayStatus.DRAFT, 1L)
                .containsEntry(QuotationDisplayStatus.SENT, 2L)
                .containsEntry(QuotationDisplayStatus.ACCEPTED, 1L)
                .containsEntry(QuotationDisplayStatus.REJECTED, 1L)
                .containsEntry(QuotationDisplayStatus.EXPIRED, 1L);
    }

    @Test
    void aWindowRestrictsTheFiguresAndComparesWithTheEquallyLongPeriodBefore() {
        // Window 11-20 Dec (10 days); previous window 1-10 Dec.
        quote(1, 101, customerA, vikram, QuotationStatus.ACCEPTED, "100", "2026-12-12T00:00:00Z", null);
        quote(2, 102, customerA, vikram, QuotationStatus.REJECTED, "100", "2026-12-13T00:00:00Z", null);
        quote(3, 103, customerA, vikram, QuotationStatus.ACCEPTED, "100", "2026-12-04T00:00:00Z", null);
        quote(4, 104, customerA, vikram, QuotationStatus.ACCEPTED, "100", "2026-12-05T00:00:00Z", null);
        quote(5, 105, customerA, vikram, QuotationStatus.REJECTED, "100", "2026-12-06T00:00:00Z", null);
        quote(6, 106, customerA, vikram, QuotationStatus.ACCEPTED, "100", "2026-11-01T00:00:00Z", null);   // outside both

        AdminQuotationStatsResponse stats = service.stats("UTC", LocalDate.parse("2026-12-11"), LocalDate.parse("2026-12-20"), null, NOW);

        assertThat(stats.quotationCount()).isEqualTo(2);
        assertThat(stats.acceptanceRate()).isEqualByComparingTo("50.0");
        assertThat(stats.acceptanceRatePrev()).isEqualByComparingTo("66.7");
    }

    @Test
    void statsRejectAHalfWindowABackwardsOneAndAnUnknownZone() {
        assertThatThrownBy(() -> service.stats("UTC", LocalDate.parse("2026-12-01"), null, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.stats("UTC", LocalDate.parse("2026-12-05"), LocalDate.parse("2026-12-01"), null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.stats("Mars/Base", null, null, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- detail ---------------------------------------------------------------------------------------

    @Test
    void theDetailHasLineItemsAndTheProfessionalsRatingAndSpecialization() {
        Quotation quotation = quote(884, 2034, customerA, vikram, QuotationStatus.SENT, "18450",
                "2026-12-10T00:00:00Z", "2026-12-31T00:00:00Z");
        quotation.getLineItems().add(QuotationLineItem.builder().id(1L).description("Epoxy grout").quantity(new BigDecimal("1"))
                .unit("lot").unitPrice(new BigDecimal("9500")).amount(new BigDecimal("9500")).build());
        quotation.getLineItems().add(QuotationLineItem.builder().id(2L).description("Labour").amount(new BigDecimal("8950")).build());
        quotation.setRejectionReason(null);
        lenient().when(timelineEventRepository.findByBookingIdOrderByCreatedAtAsc(2034L)).thenReturn(List.of(
                BookingTimelineEvent.builder().eventType(TimelineEventType.QUOTATION_SENT)
                        .createdAt(Instant.parse("2026-12-16T09:00:00Z")).build()));

        AdminQuotationResponse detail = service.get(884L);

        assertThat(detail.lineItems()).extracting("description").containsExactly("Epoxy grout", "Labour");
        assertThat(detail.professionalRating()).isEqualByComparingTo("4.8");
        assertThat(detail.professionalSpecialization()).isEqualTo("Plumbing");
        assertThat(detail.sentAt()).isEqualTo(Instant.parse("2026-12-16T09:00:00Z"));
    }

    @Test
    void anUnknownQuotationIsNotFound() {
        lenient().when(quotationRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Quotation not found: 99");
    }

    // --- reminder ----------------------------------------------------------------------------------------

    @Test
    void aReminderNotifiesTheCustomerAndIsStamped() {
        Quotation quotation = quote(884, 2034, customerA, vikram, QuotationStatus.SENT, "18450",
                "2026-12-10T00:00:00Z", "2026-12-31T00:00:00Z");
        lenient().when(timelineEventRepository.findByBookingIdOrderByCreatedAtAsc(2034L)).thenReturn(List.of());

        AdminQuotationResponse response = service.sendReminder(884L, NOW);

        verify(notificationService).create(eq(customerA), eq(NotificationType.QUOTATION_SENT),
                eq("Reminder: your quotation is waiting"), any(), eq(2034L));
        assertThat(quotation.getLastReminderAt()).isEqualTo(NOW);
        assertThat(response.lastReminderAt()).isEqualTo(NOW);
        verify(quotationRepository).save(quotation);
    }

    @Test
    void aSecondReminderWithinADayIsRateLimitedButIsAllowedAfterwards() {
        Quotation quotation = quote(884, 2034, customerA, vikram, QuotationStatus.SENT, "18450",
                "2026-12-10T00:00:00Z", null);
        lenient().when(timelineEventRepository.findByBookingIdOrderByCreatedAtAsc(2034L)).thenReturn(List.of());
        quotation.setLastReminderAt(NOW.minusSeconds(23 * 3600));

        assertThatThrownBy(() -> service.sendReminder(884L, NOW)).isInstanceOf(RateLimitExceededException.class);
        verify(notificationService, never()).create(any(), any(), any(), any(), any());

        quotation.setLastReminderAt(NOW.minusSeconds(25 * 3600));
        service.sendReminder(884L, NOW);
        verify(notificationService).create(any(), any(), any(), any(), any());
    }

    @Test
    void onlyASentQuotationCanBeChasedAndAnExpiredOneStillCan() {
        for (QuotationStatus status : Set.of(QuotationStatus.DRAFT, QuotationStatus.ACCEPTED, QuotationStatus.REJECTED)) {
            quotations.clear();
            quote(7, 700, customerA, vikram, status, "100", "2026-12-10T00:00:00Z", null);
            assertThatThrownBy(() -> service.sendReminder(7L, NOW)).isInstanceOf(InvalidStateTransitionException.class);
        }
        quotations.clear();
        quote(8, 800, customerA, vikram, QuotationStatus.SENT, "100", "2026-11-01T00:00:00Z", "2026-11-10T00:00:00Z");
        lenient().when(timelineEventRepository.findByBookingIdOrderByCreatedAtAsc(800L)).thenReturn(List.of());

        assertThat(service.sendReminder(8L, NOW).displayStatus()).isEqualTo(QuotationDisplayStatus.EXPIRED);
    }
}
