package com.velora.backend.service.report;

import com.velora.backend.dto.report.DemandHeatmapResponse;
import com.velora.backend.dto.report.ProfessionalLeaderboardResponse;
import com.velora.backend.dto.report.QuotationFunnelResponse;
import com.velora.backend.dto.report.ReportBreakdownsResponse;
import com.velora.backend.dto.report.ReportOverviewResponse;
import com.velora.backend.dto.report.ReportTrendResponse;
import com.velora.backend.dto.report.UrgentReportResponse;
import com.velora.backend.entity.booking.BookingAssignmentDecline;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.CancellationReasonCode;
import com.velora.backend.entity.booking.CancelledBy;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.booking.BookingAssignmentDeclineRepository;
import com.velora.backend.repository.booking.BookingReportQueries.BookingFact;
import com.velora.backend.repository.booking.BookingReportQueries.EventFact;
import com.velora.backend.repository.booking.BookingReportQueries.Filter;
import com.velora.backend.repository.booking.BookingReportQueries.JobCount;
import com.velora.backend.repository.booking.BookingReportQueries.Milestone;
import com.velora.backend.repository.booking.BookingReportQueries.QuotationFact;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Filter NONE = Filter.none();

    @Mock private BookingRepository bookings;
    @Mock private BookingAssignmentDeclineRepository declines;
    @Mock private ProfessionalProfileRepository profiles;

    private ReportService service;
    private ReportWindow window;

    @BeforeEach
    void setUp() {
        service = new ReportService(bookings, declines, profiles);
        window = ReportWindow.of(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-10"), "UTC", NOW);
        // by default nothing happened in any window
        lenient().when(bookings.bookingFacts(any(), any(), any())).thenReturn(List.of());
        lenient().when(bookings.milestones(any(), any(), any())).thenReturn(List.of());
        lenient().when(bookings.quotationFacts(any(), any(), any())).thenReturn(List.of());
        lenient().when(bookings.eventFacts(any(), any(), any(), any())).thenReturn(List.of());
        lenient().when(bookings.customerIdsBefore(any())).thenReturn(Set.of());
        lenient().when(bookings.jobCounts(any(), any(), any())).thenReturn(List.of());
    }

    private static BookingFact fact(long id, long customer, String created, RequestType type, boolean urgent,
                                    Long category, String categoryName, Long parent, String parentName, String city) {
        return new BookingFact(id, customer, Instant.parse(created), BookingStatus.PENDING, type, urgent, category,
                categoryName, parent, parentName, city, null);
    }

    private static BookingFact simple(long id, long customer, String created) {
        return fact(id, customer, created, RequestType.INDIVIDUAL_SERVICE, false, null, null, null, null, null);
    }

    private static Milestone assigned(long booking, String at) {
        return new Milestone(booking, TimelineEventType.ASSIGNED, BookingStatus.PENDING, Instant.parse(at));
    }

    // ---- overview -------------------------------------------------------------------------------------

    @Test
    void overviewBuildsTheFunnelAsACohortAndTheKpis() {
        when(bookings.bookingFacts(eq(window.start()), eq(window.end()), any())).thenReturn(List.of(
                simple(1, 10, "2026-12-02T10:00:00Z"), simple(2, 11, "2026-12-03T10:00:00Z"),
                simple(3, 12, "2026-12-04T10:00:00Z"), simple(4, 10, "2026-12-05T10:00:00Z")));
        when(bookings.milestones(eq(window.start()), eq(window.end()), any())).thenReturn(List.of(
                assigned(1, "2026-12-02T10:10:00Z"),
                new Milestone(1L, TimelineEventType.COMPLETED, BookingStatus.COMPLETED, Instant.parse("2026-12-04T10:00:00Z")),
                assigned(2, "2026-12-03T10:40:00Z"),
                new Milestone(2L, TimelineEventType.STATUS_CHANGED, BookingStatus.CONFIRMED, Instant.parse("2026-12-03T12:00:00Z")),
                assigned(3, "2026-12-04T10:20:00Z"),
                assigned(3, "2026-12-04T11:00:00Z")));                 // a later reassignment must not reset it
        when(bookings.customerIdsBefore(window.start())).thenReturn(Set.of(10L));
        when(bookings.quotationFacts(eq(window.start()), eq(window.end()), any())).thenReturn(List.of(
                new QuotationFact(1L, QuotationStatus.ACCEPTED, new BigDecimal("1000"), null, null, null, null),
                new QuotationFact(2L, QuotationStatus.REJECTED, new BigDecimal("3000"), null, null, null, null),
                new QuotationFact(3L, QuotationStatus.SENT, new BigDecimal("2000"), Instant.parse("2026-12-05T00:00:00Z"), null, null, null)));

        ReportOverviewResponse r = service.overview(window, NONE, NOW);

        assertThat(r.funnel().submitted()).isEqualTo(4);
        assertThat(r.funnel().assigned()).isEqualTo(3);        // 1 (completed), 2 (confirmed), 3 (assigned)
        assertThat(r.funnel().confirmed()).isEqualTo(2);       // completing implies having confirmed
        assertThat(r.funnel().completed()).isEqualTo(1);
        assertThat(r.funnel().assignedPercent()).isEqualByComparingTo("75.0");
        assertThat(r.funnel().overallConversionPercent()).isEqualByComparingTo("25.0");

        assertThat(r.kpis().medianTimeToAssignMinutes().value()).isEqualByComparingTo("20.0");   // 10, 20, 40 → first assignment only
        assertThat(r.kpis().medianTimeToAssignMinutes().sampleSize()).isEqualTo(3);
        assertThat(r.timeToAssign().buckets()).extracting(ReportOverviewResponse.Bucket::count).containsExactly(1L, 1L, 1L, 0L, 0L);
        assertThat(r.timeToAssign().buckets().get(0).key()).isEqualTo("LT_15");
        assertThat(r.kpis().customerRepeatRate().value()).isEqualByComparingTo("33.3");           // only customer 10 had booked before
        assertThat(r.kpis().quotationAcceptanceRate().value()).isEqualByComparingTo("33.3");       // 1 / (1 accepted + 1 rejected + 1 expired)
        assertThat(r.kpis().avgQuotationValue().value()).isEqualByComparingTo("2000.00");
        assertThat(r.previousFrom()).isEqualTo(LocalDate.parse("2026-11-21"));
    }

    @Test
    void aWindowWithNoDataGivesNullsNotZerosAndNoChange() {
        ReportOverviewResponse r = service.overview(window, NONE, NOW);

        assertThat(r.funnel().submitted()).isZero();
        assertThat(r.funnel().assignedPercent()).isNull();
        assertThat(r.kpis().customerRepeatRate().value()).isNull();
        assertThat(r.kpis().quotationAcceptanceRate().value()).isNull();
        assertThat(r.kpis().avgQuotationValue().value()).isNull();
        assertThat(r.kpis().medianTimeToAssignMinutes().value()).isNull();
        assertThat(r.kpis().avgQuotationValue().change()).isNull();
        assertThat(r.timeToAssign().sampleSize()).isZero();
    }

    @Test
    void theChangeComparesWithThePreviousPeriodAndIsOmittedWhenItHasNoData() {
        when(bookings.bookingFacts(eq(window.start()), eq(window.end()), any())).thenReturn(List.of(simple(1, 10, "2026-12-02T10:00:00Z")));
        when(bookings.bookingFacts(eq(window.previousStart()), eq(window.previousEnd()), any())).thenReturn(List.of(simple(9, 10, "2026-11-25T10:00:00Z")));
        when(bookings.milestones(eq(window.start()), eq(window.end()), any())).thenReturn(List.of(assigned(1, "2026-12-02T10:15:00Z")));
        when(bookings.milestones(eq(window.previousStart()), eq(window.previousEnd()), any())).thenReturn(List.of(assigned(9, "2026-11-25T10:30:00Z")));

        ReportOverviewResponse r = service.overview(window, NONE, NOW);

        var median = r.kpis().medianTimeToAssignMinutes();
        assertThat(median.value()).isEqualByComparingTo("15.0");
        assertThat(median.previous()).isEqualByComparingTo("30.0");
        assertThat(median.change()).isEqualByComparingTo("-15.0");
        assertThat(median.changePercent()).isEqualByComparingTo("-50.0");
        assertThat(r.kpis().avgQuotationValue().change()).isNull();      // nothing was quoted in either period
    }

    // ---- breakdowns -----------------------------------------------------------------------------------

    @Test
    void breakdownsRollSubCategoriesUpGroupTheRestAndAlwaysAddUp() {
        when(bookings.bookingFacts(eq(window.start()), eq(window.end()), any())).thenReturn(List.of(
                fact(1, 1, "2026-12-02T10:00:00Z", RequestType.INDIVIDUAL_SERVICE, false, 31L, "Wall painting", 3L, "Painting", "Pune"),
                fact(2, 1, "2026-12-02T11:00:00Z", RequestType.INDIVIDUAL_SERVICE, false, 3L, "Painting", null, null, "Pune"),
                fact(3, 2, "2026-12-03T10:00:00Z", RequestType.FULL_HOME_PROJECT, false, 5L, "Plumbing", null, null, null),
                fact(4, 3, "2026-12-03T11:00:00Z", RequestType.FULL_HOME_PROJECT, false, null, null, null, null, "Mumbai"),
                fact(5, 4, "2026-12-04T10:00:00Z", RequestType.INDIVIDUAL_SERVICE, false, 6L, "Carpentry", null, null, "Delhi NCR")));
        when(bookings.eventFacts(any(), eq(window.start()), eq(window.end()), any())).thenReturn(List.of(
                new EventFact(1L, TimelineEventType.CANCELLED, BookingStatus.CANCELLED, Instant.parse("2026-12-05T10:00:00Z"), CancellationReasonCode.PRICE_MISMATCH, CancelledBy.CUSTOMER),
                new EventFact(2L, TimelineEventType.CANCELLED, BookingStatus.CANCELLED, Instant.parse("2026-12-05T11:00:00Z"), CancellationReasonCode.PRICE_MISMATCH, CancelledBy.ADMIN),
                new EventFact(3L, TimelineEventType.CANCELLED, BookingStatus.CANCELLED, Instant.parse("2026-12-05T12:00:00Z"), null, null)));

        ReportBreakdownsResponse r = service.breakdowns(window.from(), window.to(), "UTC", null, null, null, 2);

        assertThat(r.total()).isEqualTo(5);
        assertThat(r.byCategory()).extracting(ReportBreakdownsResponse.CategoryRow::name)
                .containsExactly("Painting", "Carpentry", "Other");                // 31 rolled into Painting (2), then ties by name; limit 2 + Other
        assertThat(r.byCategory().get(0).count()).isEqualTo(2);
        assertThat(r.byCategory().get(0).categoryId()).isEqualTo(3L);
        assertThat(r.byCategory().stream().mapToLong(ReportBreakdownsResponse.CategoryRow::count).sum()).isEqualTo(5);
        assertThat(r.byCity()).extracting(ReportBreakdownsResponse.CityRow::city).containsExactly("Pune", "Delhi NCR", "Other");
        assertThat(r.byCity().stream().mapToLong(ReportBreakdownsResponse.CityRow::count).sum()).isEqualTo(5);   // Unknown + Mumbai fold into Other
        assertThat(r.byType().get(RequestType.FULL_HOME_PROJECT).count()).isEqualTo(2);
        assertThat(r.byType().get(RequestType.INDIVIDUAL_SERVICE).percent()).isEqualByComparingTo("60.0");
        assertThat(r.cancellations().total()).isEqualTo(3);
        assertThat(r.cancellations().byReason().get(0).code()).isEqualTo(CancellationReasonCode.PRICE_MISMATCH);
        assertThat(r.cancellations().byReason().get(0).percent()).isEqualByComparingTo("66.7");
        assertThat(r.cancellations().byReason()).extracting(ReportBreakdownsResponse.ReasonRow::code)
                .contains(CancellationReasonCode.UNKNOWN);                          // old rows without a code
        assertThat(r.cancellations().byCancelledBy()).containsEntry(CancelledBy.ADMIN, 1L).containsEntry(CancelledBy.CUSTOMER, 2L);
    }

    @Test
    void anUnknownCityAndAnUncategorisedRequestAreShownNotDropped() {
        when(bookings.bookingFacts(eq(window.start()), eq(window.end()), any())).thenReturn(List.of(simple(1, 1, "2026-12-02T10:00:00Z")));

        ReportBreakdownsResponse r = service.breakdowns(window.from(), window.to(), "UTC", null, null, null, null);

        assertThat(r.byCity()).extracting(ReportBreakdownsResponse.CityRow::city).containsExactly("Unknown");
        assertThat(r.byCategory().get(0).name()).isEqualTo("Uncategorised");
        assertThat(r.byCategory().get(0).categoryId()).isNull();
    }

    // ---- professionals --------------------------------------------------------------------------------

    private static ProfessionalProfile pro(long id, String name, String city, String rating, int ratings, String specialization) {
        User user = User.builder().id(id).fullName(name).role(Role.PROFESSIONAL).build();
        return ProfessionalProfile.builder().user(user).city(city).specialization(specialization)
                .averageRating(rating == null ? null : new BigDecimal(rating)).ratingCount(ratings).build();
    }

    @Test
    void theLeaderboardCountsJobsInTheWindowIncludingDeclinesAndPicksTheMainCategory() {
        when(profiles.findByApprovalStatus(any())).thenReturn(List.of(
                pro(1, "Rajesh", "Bengaluru", "4.9", 64, "Renovation"),
                pro(2, "Manoj", "Mumbai", "4.8", 58, "Painting"),
                pro(3, "Newbie", "Pune", null, 0, "Plumbing")));
        when(bookings.jobCounts(any(), any(), any())).thenReturn(List.of(
                new JobCount(1L, 3L, "Wall", 2L, "Renovation", TimelineEventType.ASSIGNED, 10),
                new JobCount(1L, 3L, "Wall", 2L, "Renovation", TimelineEventType.COMPLETED, 8),
                new JobCount(1L, 9L, "Tiling", null, null, TimelineEventType.COMPLETED, 1),
                new JobCount(2L, 4L, "Paint", null, null, TimelineEventType.ASSIGNED, 4)));
        BookingAssignmentDecline decline = BookingAssignmentDecline.builder().professional(User.builder().id(1L).build()).build();
        when(declines.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any())).thenReturn(List.of(decline));

        ProfessionalLeaderboardResponse r = service.professionals(window.from(), window.to(), "UTC", null, null,
                "rating", false, 0, 10);

        assertThat(r.totalActiveProfessionals()).isEqualTo(3);
        assertThat(r.content()).extracting(ProfessionalLeaderboardResponse.Row::name).containsExactly("Rajesh", "Manoj", "Newbie");
        var rajesh = r.content().get(0);
        assertThat(rajesh.jobsCompleted()).isEqualTo(9);
        assertThat(rajesh.jobsAssigned()).isEqualTo(11);                     // 10 assigned + 1 declined
        assertThat(rajesh.declineCount()).isEqualTo(1);
        assertThat(rajesh.completionRate()).isEqualByComparingTo("81.8");
        assertThat(rajesh.primaryCategory()).isEqualTo("Renovation");        // 8 completed under the parent beats 1 in Tiling
        assertThat(r.content().get(1).primaryCategory()).isEqualTo("Paint");   // nothing completed: falls back to assigned
        var newbie = r.content().get(2);
        assertThat(newbie.completionRate()).isNull();                         // nothing assigned: no rate, not 0
        assertThat(newbie.primaryCategory()).isEqualTo("Plumbing");           // profile specialization as the last resort
    }

    @Test
    void theLeaderboardSortsFiltersAndPagesAndKeepsMissingValuesLast() {
        when(profiles.findByApprovalStatus(any())).thenReturn(List.of(
                pro(1, "A", "Pune", "4.0", 5, "x"), pro(2, "B", "Pune", null, 0, "x"), pro(3, "C", "Mumbai", "4.5", 9, "x")));
        when(bookings.jobCounts(any(), any(), any())).thenReturn(List.of(
                new JobCount(1L, 3L, "Wall", null, null, TimelineEventType.COMPLETED, 2),
                new JobCount(1L, 3L, "Wall", null, null, TimelineEventType.ASSIGNED, 4),
                new JobCount(3L, 3L, "Wall", null, null, TimelineEventType.COMPLETED, 7),
                new JobCount(3L, 3L, "Wall", null, null, TimelineEventType.ASSIGNED, 7)));

        var byRating = service.professionals(window.from(), window.to(), "UTC", null, null, "rating", true, 0, 10);
        assertThat(byRating.content()).extracting(ProfessionalLeaderboardResponse.Row::name).containsExactly("A", "C", "B");   // missing last even ascending

        var byJobs = service.professionals(window.from(), window.to(), "UTC", null, null, "jobsCompleted", false, 0, 10);
        assertThat(byJobs.content()).extracting(ProfessionalLeaderboardResponse.Row::name).containsExactly("C", "A", "B");

        var byCompletion = service.professionals(window.from(), window.to(), "UTC", null, null, "completionRate", false, 0, 10);
        assertThat(byCompletion.content()).extracting(ProfessionalLeaderboardResponse.Row::name).containsExactly("C", "A", "B");

        var inPune = service.professionals(window.from(), window.to(), "UTC", null, "pune", "rating", false, 0, 10);
        assertThat(inPune.totalElements()).isEqualTo(2);
        assertThat(inPune.totalActiveProfessionals()).isEqualTo(3);           // the "of N" ignores filters

        var withCategory = service.professionals(window.from(), window.to(), "UTC", 3L, null, "rating", false, 0, 10);
        assertThat(withCategory.content()).extracting(ProfessionalLeaderboardResponse.Row::name).containsExactly("C", "A");   // B did no jobs there

        var page2 = service.professionals(window.from(), window.to(), "UTC", null, null, "rating", false, 1, 2);
        assertThat(page2.content()).hasSize(1);
        assertThat(page2.totalPages()).isEqualTo(2);
        assertThat(page2.last()).isTrue();
        assertThatThrownBy(() -> service.professionals(window.from(), window.to(), "UTC", null, null, "name", false, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- tier 2 ---------------------------------------------------------------------------------------

    @Test
    void theTrendIsDailyForShortWindowsAndWeeklyFromMondayForLongOnes() {
        when(bookings.bookingFacts(any(), any(), any())).thenReturn(List.of(simple(1, 1, "2026-12-02T10:00:00Z"), simple(2, 1, "2026-12-02T12:00:00Z")));
        when(bookings.eventFacts(any(), any(), any(), any())).thenReturn(List.of(
                new EventFact(1L, TimelineEventType.COMPLETED, BookingStatus.COMPLETED, Instant.parse("2026-12-03T10:00:00Z"), null, null)));
        when(bookings.quotationFacts(any(), any(), any())).thenReturn(List.of(
                new QuotationFact(1L, QuotationStatus.SENT, new BigDecimal("500"), null, null, Instant.parse("2026-12-02T09:00:00Z"), null)));

        ReportTrendResponse daily = service.trend(window.from(), window.to(), "UTC", null, null, null);
        assertThat(daily.granularity()).isEqualTo("DAY");
        assertThat(daily.points()).hasSize(10);                                // zeros included
        assertThat(daily.points().get(1).date()).isEqualTo(LocalDate.parse("2026-12-02"));
        assertThat(daily.points().get(1).created()).isEqualTo(2);
        assertThat(daily.points().get(1).quotedValue()).isEqualByComparingTo("500");
        assertThat(daily.points().get(2).completed()).isEqualTo(1);

        ReportTrendResponse weekly = service.trend(LocalDate.parse("2026-09-01"), LocalDate.parse("2026-12-10"), "UTC", null, null, null);
        assertThat(weekly.granularity()).isEqualTo("WEEK");
        assertThat(weekly.points().get(0).date()).isEqualTo(LocalDate.parse("2026-08-31"));   // the Monday on or before 1 Sep
        assertThat(weekly.points()).allSatisfy(p -> assertThat(p.date().getDayOfWeek().getValue()).isEqualTo(1));
        assertThat(weekly.points().stream().mapToLong(ReportTrendResponse.Point::created).sum()).isEqualTo(2);
    }

    @Test
    void theHeatmapCountsByWeekdayAndHourInTheRequestedZone() {
        // 2026-12-07 is a Monday; 20:00Z is 01:30 on Tuesday in Kolkata
        when(bookings.bookingFacts(any(), any(), any())).thenReturn(List.of(
                simple(1, 1, "2026-12-07T09:15:00Z"), simple(2, 1, "2026-12-07T09:45:00Z"), simple(3, 1, "2026-12-07T20:00:00Z")));

        DemandHeatmapResponse utc = service.demandHeatmap(window.from(), window.to(), "UTC", null, null, null);
        assertThat(utc.rows()).hasSize(7);
        assertThat(utc.rows().get(0).weekday()).isEqualTo("Monday");
        assertThat(utc.rows().get(0).hours()).hasSize(24);
        assertThat(utc.rows().get(0).hours().get(9)).isEqualTo(2);
        assertThat(utc.max()).isEqualTo(2);
        assertThat(utc.total()).isEqualTo(3);

        DemandHeatmapResponse ist = service.demandHeatmap(window.from(), window.to(), "Asia/Kolkata", null, null, null);
        assertThat(ist.rows().get(1).hours().get(1)).isEqualTo(1);              // Tuesday 01:xx
        assertThat(ist.rows().get(0).hours().get(14)).isEqualTo(1);             // 09:15Z = Monday 14:45
        assertThat(ist.rows().get(0).hours().get(15)).isEqualTo(1);             // 09:45Z = Monday 15:15
    }

    @Test
    void theQuotationFunnelCountsEachOutcomeAndTheMedianHoursToDecide() {
        Instant sent = Instant.parse("2026-12-02T00:00:00Z");
        when(bookings.quotationFacts(eq(window.start()), eq(window.end()), any())).thenReturn(List.of(
                new QuotationFact(1L, QuotationStatus.ACCEPTED, BigDecimal.TEN, null, sent.plusSeconds(60), sent, sent.plusSeconds(2 * 3600)),
                new QuotationFact(2L, QuotationStatus.REJECTED, BigDecimal.TEN, null, sent.plusSeconds(60), sent, sent.plusSeconds(6 * 3600)),
                new QuotationFact(3L, QuotationStatus.SENT, BigDecimal.TEN, Instant.parse("2026-12-05T00:00:00Z"), null, sent, null),
                new QuotationFact(4L, QuotationStatus.SENT, BigDecimal.TEN, Instant.parse("2026-12-30T00:00:00Z"), sent, sent, null)));

        QuotationFunnelResponse r = service.quotationFunnel(window, NONE, NOW);

        assertThat(r.sent()).isEqualTo(4);
        assertThat(r.viewed()).isEqualTo(3);
        assertThat(r.accepted()).isEqualTo(1);
        assertThat(r.rejected()).isEqualTo(1);
        assertThat(r.expired()).isEqualTo(1);        // #3 is past its validity
        assertThat(r.awaiting()).isEqualTo(1);       // #4 still valid
        assertThat(r.acceptanceRate()).isEqualByComparingTo("33.3");
        assertThat(r.medianHoursToDecision()).isEqualByComparingTo("4.0");
        assertThat(r.decisionSampleSize()).isEqualTo(2);
    }

    @Test
    void urgentRequestsAreComparedWithNormalOnesOnFirstAssignmentTime() {
        when(bookings.bookingFacts(any(), any(), any())).thenReturn(List.of(
                fact(1, 1, "2026-12-02T10:00:00Z", RequestType.INDIVIDUAL_SERVICE, true, null, null, null, null, null),
                fact(2, 2, "2026-12-02T10:00:00Z", RequestType.INDIVIDUAL_SERVICE, false, null, null, null, null, null),
                fact(3, 3, "2026-12-02T10:00:00Z", RequestType.INDIVIDUAL_SERVICE, false, null, null, null, null, null),
                fact(4, 4, "2026-12-02T10:00:00Z", RequestType.INDIVIDUAL_SERVICE, false, null, null, null, null, null)));
        when(bookings.milestones(any(), any(), any())).thenReturn(List.of(
                assigned(1, "2026-12-02T10:05:00Z"), assigned(2, "2026-12-02T10:30:00Z"), assigned(3, "2026-12-02T11:30:00Z")));

        UrgentReportResponse r = service.urgent(window.from(), window.to(), "UTC", null, null, null);

        assertThat(r.total()).isEqualTo(4);
        assertThat(r.urgentCount()).isEqualTo(1);
        assertThat(r.urgentPercent()).isEqualByComparingTo("25.0");
        assertThat(r.urgent().medianTimeToAssignMinutes()).isEqualByComparingTo("5.0");
        assertThat(r.normal().count()).isEqualTo(3);
        assertThat(r.normal().assignedCount()).isEqualTo(2);                    // #4 never got anyone
        assertThat(r.normal().medianTimeToAssignMinutes()).isEqualByComparingTo("60.0");   // median of 30 and 90
    }

    @Test
    void medianAndPercentHandleEdges() {
        assertThat(ReportService.median(List.of())).isNull();
        assertThat(ReportService.median(List.of(3.0, 1.0, 2.0))).isEqualByComparingTo("2.0");
        assertThat(ReportService.median(List.of(1.0, 2.0))).isEqualByComparingTo("1.5");
        assertThat(ReportService.percent(1, 0)).isNull();
        assertThat(ReportService.percent(2, 3)).isEqualByComparingTo("66.7");
    }
}
