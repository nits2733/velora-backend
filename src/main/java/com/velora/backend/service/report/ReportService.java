package com.velora.backend.service.report;

import com.velora.backend.dto.report.DemandHeatmapResponse;
import com.velora.backend.dto.report.ProfessionalLeaderboardResponse;
import com.velora.backend.dto.report.QuotationFunnelResponse;
import com.velora.backend.dto.report.ReportBreakdownsResponse;
import com.velora.backend.dto.report.ReportBreakdownsResponse.CategoryRow;
import com.velora.backend.dto.report.ReportBreakdownsResponse.CityRow;
import com.velora.backend.dto.report.ReportBreakdownsResponse.ReasonRow;
import com.velora.backend.dto.report.ReportBreakdownsResponse.TypeRow;
import com.velora.backend.dto.report.ReportKpi;
import com.velora.backend.dto.report.ReportOverviewResponse;
import com.velora.backend.dto.report.ReportOverviewResponse.Bucket;
import com.velora.backend.dto.report.ReportTrendResponse;
import com.velora.backend.dto.report.UrgentReportResponse;
import com.velora.backend.entity.booking.BookingAssignmentDecline;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.CancelledBy;
import com.velora.backend.entity.booking.CancellationReasonCode;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.repository.booking.BookingAssignmentDeclineRepository;
import com.velora.backend.repository.booking.BookingReportQueries.BookingFact;
import com.velora.backend.repository.booking.BookingReportQueries.EventFact;
import com.velora.backend.repository.booking.BookingReportQueries.Filter;
import com.velora.backend.repository.booking.BookingReportQueries.JobCount;
import com.velora.backend.repository.booking.BookingReportQueries.Milestone;
import com.velora.backend.repository.booking.BookingReportQueries.QuotationFact;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * The admin Reports page. Every method cuts its numbers from one {@link ReportWindow} and one filter, reading narrow
 * column sets (see {@code BookingReportQueries}) and doing the arithmetic here, so the funnel, the category list and
 * the city list of the same request always agree. Results are cached for a minute (key = all parameters).
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    static final int DEFAULT_LIMIT = 6;
    static final int MAX_LIMIT = 20;
    /** Beyond this many days the trend is weekly, to keep a chart readable. */
    static final int WEEKLY_AFTER_DAYS = 60;

    private static final List<String[]> BUCKETS = List.of(
            new String[]{"LT_15", "< 15 mins"}, new String[]{"15_30", "15 – 30 mins"}, new String[]{"30_60", "30 – 60 mins"},
            new String[]{"60_120", "1 – 2 hours"}, new String[]{"GT_120", "> 2 hours"});

    private final BookingRepository bookingRepository;
    private final BookingAssignmentDeclineRepository declineRepository;
    private final ProfessionalProfileRepository profileRepository;

    // ---- overview -----------------------------------------------------------------------------------

    @Cacheable(cacheNames = "adminReports", key = "'overview|' + #from + '|' + #to + '|' + #zone + '|' + #categoryId + '|' + #city + '|' + #requestType")
    @Transactional(readOnly = true)
    public ReportOverviewResponse overview(LocalDate from, LocalDate to, String zone, Long categoryId, String city,
                                           RequestType requestType) {
        Instant now = Instant.now();
        return overview(ReportWindow.of(from, to, zone, now), new Filter(categoryId, city, requestType), now);
    }

    ReportOverviewResponse overview(ReportWindow w, Filter filter, Instant now) {
        Period current = period(w.start(), w.end(), filter, now);
        Period previous = period(w.previousStart(), w.previousEnd(), filter, now);

        ReportOverviewResponse.Kpis kpis = new ReportOverviewResponse.Kpis(
                ReportKpi.of(current.repeatRate, previous.repeatRate, null),
                ReportKpi.of(current.acceptanceRate, previous.acceptanceRate, null),
                ReportKpi.of(current.avgQuotationValue, previous.avgQuotationValue, null),
                ReportKpi.of(current.medianMinutes, previous.medianMinutes, (long) current.assignMinutes.size()));

        long submitted = current.submitted;
        ReportOverviewResponse.Funnel funnel = new ReportOverviewResponse.Funnel(submitted, current.assigned,
                current.confirmed, current.completed, percent(current.assigned, submitted),
                percent(current.confirmed, submitted), percent(current.completed, submitted),
                percent(current.completed, submitted));

        long[] counts = new long[BUCKETS.size()];
        for (double minutes : current.assignMinutes) {
            counts[bucketOf(minutes)]++;
        }
        long sample = current.assignMinutes.size();
        List<Bucket> buckets = new ArrayList<>();
        for (int i = 0; i < BUCKETS.size(); i++) {
            buckets.add(new Bucket(BUCKETS.get(i)[0], BUCKETS.get(i)[1], counts[i], percent(counts[i], sample)));
        }
        return new ReportOverviewResponse(w.from(), w.to(), w.previousFrom(), w.previousTo(), kpis, funnel,
                new ReportOverviewResponse.TimeToAssign(sample, buckets));
    }

    /** The numbers of one period, computed the same way for the current and the previous window. */
    private record Period(long submitted, long assigned, long confirmed, long completed, List<Double> assignMinutes,
                          BigDecimal medianMinutes, BigDecimal repeatRate, BigDecimal acceptanceRate,
                          BigDecimal avgQuotationValue) {
    }

    private Period period(Instant start, Instant end, Filter filter, Instant now) {
        List<BookingFact> facts = bookingRepository.bookingFacts(start, end, filter);
        Funnel funnel = funnelOf(facts, bookingRepository.milestones(start, end, filter));

        Set<Long> customers = new HashSet<>();
        facts.forEach(f -> customers.add(f.customerId()));
        BigDecimal repeat = null;
        if (!customers.isEmpty()) {
            Set<Long> earlier = bookingRepository.customerIdsBefore(start);
            long repeaters = customers.stream().filter(earlier::contains).count();
            repeat = percent(repeaters, customers.size());
        }

        List<QuotationFact> quotations = bookingRepository.quotationFacts(start, end, filter);
        List<Double> minutes = new ArrayList<>(funnel.assignMinutes.values());
        return new Period(facts.size(), funnel.assigned, funnel.confirmed, funnel.completed, minutes, median(minutes),
                repeat, acceptanceRate(quotations, now), averageAmount(quotations));
    }

    /** How far each booking of a cohort got. Reaching a later stage counts as reaching the earlier ones. */
    private static final class Funnel {
        long assigned;
        long confirmed;
        long completed;
        /** bookingId → minutes from creation to first assignment, for bookings with an ASSIGNED event. */
        final Map<Long, Double> assignMinutes = new HashMap<>();
    }

    private static Funnel funnelOf(List<BookingFact> facts, List<Milestone> milestones) {
        Map<Long, Instant> firstAssigned = new HashMap<>();
        Set<Long> confirmed = new HashSet<>();
        Set<Long> completed = new HashSet<>();
        for (Milestone m : milestones) {
            if (m.type() == TimelineEventType.ASSIGNED) {
                firstAssigned.merge(m.bookingId(), m.firstAt(), (a, b) -> a.isBefore(b) ? a : b);
            } else if (m.type() == TimelineEventType.COMPLETED || m.toStatus() == BookingStatus.COMPLETED) {
                completed.add(m.bookingId());
            } else if (m.toStatus() == BookingStatus.CONFIRMED) {
                confirmed.add(m.bookingId());
            }
        }
        Funnel funnel = new Funnel();
        for (BookingFact f : facts) {
            boolean done = completed.contains(f.id());
            boolean confirm = done || confirmed.contains(f.id());
            boolean assign = confirm || firstAssigned.containsKey(f.id());
            funnel.completed += done ? 1 : 0;
            funnel.confirmed += confirm ? 1 : 0;
            funnel.assigned += assign ? 1 : 0;
            Instant assignedAt = firstAssigned.get(f.id());
            if (assignedAt != null) {
                funnel.assignMinutes.put(f.id(), Math.max(0, Duration.between(f.createdAt(), assignedAt).toSeconds() / 60.0));
            }
        }
        return funnel;
    }

    private static int bucketOf(double minutes) {
        return minutes < 15 ? 0 : minutes < 30 ? 1 : minutes < 60 ? 2 : minutes < 120 ? 3 : 4;
    }

    private static boolean expired(QuotationFact q, Instant now) {
        return q.status() == QuotationStatus.SENT && q.validUntil() != null && q.validUntil().isBefore(now);
    }

    private static BigDecimal acceptanceRate(List<QuotationFact> quotations, Instant now) {
        long accepted = quotations.stream().filter(q -> q.status() == QuotationStatus.ACCEPTED).count();
        long rejected = quotations.stream().filter(q -> q.status() == QuotationStatus.REJECTED).count();
        long expired = quotations.stream().filter(q -> expired(q, now)).count();
        return percent(accepted, accepted + rejected + expired);
    }

    private static BigDecimal averageAmount(List<QuotationFact> quotations) {
        if (quotations.isEmpty()) {
            return null;
        }
        BigDecimal sum = quotations.stream().map(QuotationFact::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(quotations.size()), 2, RoundingMode.HALF_UP);
    }

    // ---- breakdowns ---------------------------------------------------------------------------------

    @Cacheable(cacheNames = "adminReports", key = "'breakdowns|' + #from + '|' + #to + '|' + #zone + '|' + #categoryId + '|' + #city + '|' + #requestType + '|' + #limit")
    @Transactional(readOnly = true)
    public ReportBreakdownsResponse breakdowns(LocalDate from, LocalDate to, String zone, Long categoryId, String city,
                                               RequestType requestType, Integer limit) {
        ReportWindow w = ReportWindow.of(from, to, zone, Instant.now());
        Filter filter = new Filter(categoryId, city, requestType);
        int top = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(limit, 1), MAX_LIMIT);

        List<BookingFact> facts = bookingRepository.bookingFacts(w.start(), w.end(), filter);
        long total = facts.size();

        Map<Long, Long> byCategory = new LinkedHashMap<>();
        Map<Long, String> categoryNames = new HashMap<>();
        Map<String, Long> byCity = new HashMap<>();
        Map<RequestType, Long> byType = new EnumMap<>(RequestType.class);
        for (RequestType type : RequestType.values()) {
            byType.put(type, 0L);
        }
        for (BookingFact f : facts) {
            Long id = f.parentId() != null ? f.parentId() : f.categoryId();
            String name = f.parentId() != null ? f.parentName() : f.categoryName();
            long key = id == null ? -1L : id;
            byCategory.merge(key, 1L, Long::sum);
            categoryNames.putIfAbsent(key, id == null ? "Uncategorised" : name);
            byCity.merge(f.city() == null ? "Unknown" : f.city(), 1L, Long::sum);
            byType.merge(f.requestType(), 1L, Long::sum);
        }

        List<CategoryRow> categories = byCategory.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed().thenComparing(e -> categoryNames.get(e.getKey())))
                .map(e -> new CategoryRow(e.getKey() == -1L ? null : e.getKey(), categoryNames.get(e.getKey()),
                        e.getValue(), percent(e.getValue(), total)))
                .toList();
        List<CategoryRow> topCategories = new ArrayList<>(categories.stream().limit(top).toList());
        long restCategories = categories.stream().skip(top).mapToLong(CategoryRow::count).sum();
        if (restCategories > 0) {
            topCategories.add(new CategoryRow(null, "Other", restCategories, percent(restCategories, total)));
        }

        List<CityRow> cities = byCity.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .map(e -> new CityRow(e.getKey(), e.getValue(), percent(e.getValue(), total))).toList();
        List<CityRow> topCities = new ArrayList<>(cities.stream().limit(top).toList());
        long restCities = cities.stream().skip(top).mapToLong(CityRow::count).sum();
        if (restCities > 0) {
            topCities.add(new CityRow("Other", restCities, percent(restCities, total)));
        }

        Map<RequestType, TypeRow> types = new EnumMap<>(RequestType.class);
        byType.forEach((type, count) -> types.put(type, new TypeRow(count, percent(count, total))));

        return new ReportBreakdownsResponse(total, topCategories, topCities, types, cancellations(w, filter));
    }

    private ReportBreakdownsResponse.Cancellations cancellations(ReportWindow w, Filter filter) {
        List<EventFact> cancelled = bookingRepository.eventFacts(List.of(TimelineEventType.CANCELLED), w.start(), w.end(), filter);
        Map<CancellationReasonCode, Long> reasons = new EnumMap<>(CancellationReasonCode.class);
        Map<CancelledBy, Long> by = new EnumMap<>(CancelledBy.class);
        by.put(CancelledBy.CUSTOMER, 0L);
        by.put(CancelledBy.ADMIN, 0L);
        for (EventFact e : cancelled) {
            reasons.merge(e.reasonCode() == null ? CancellationReasonCode.UNKNOWN : e.reasonCode(), 1L, Long::sum);
            by.merge(e.cancelledBy() == null ? CancelledBy.CUSTOMER : e.cancelledBy(), 1L, Long::sum);
        }
        long total = cancelled.size();
        List<ReasonRow> rows = reasons.entrySet().stream()
                .sorted(Map.Entry.<CancellationReasonCode, Long>comparingByValue().reversed())
                .map(e -> new ReasonRow(e.getKey(), e.getValue(), percent(e.getValue(), total))).toList();
        return new ReportBreakdownsResponse.Cancellations(total, rows, by);
    }

    // ---- professionals ------------------------------------------------------------------------------

    @Cacheable(cacheNames = "adminReports", key = "'professionals|' + #from + '|' + #to + '|' + #zone + '|' + #categoryId + '|' + #city + '|' + #sortBy + '|' + #ascending + '|' + #page + '|' + #size")
    @Transactional(readOnly = true)
    public ProfessionalLeaderboardResponse professionals(LocalDate from, LocalDate to, String zone, Long categoryId,
                                                         String city, String sortBy, boolean ascending, int page, int size) {
        ReportWindow w = ReportWindow.of(from, to, zone, Instant.now());
        String sort = sortBy == null || sortBy.isBlank() ? "rating" : sortBy;
        if (!List.of("rating", "completionRate", "jobsCompleted").contains(sort)) {
            throw new IllegalArgumentException("sortBy must be rating, completionRate or jobsCompleted");
        }

        List<ProfessionalProfile> active = profileRepository.findByApprovalStatus(ProfessionalApprovalStatus.APPROVED).stream()
                .filter(p -> p.getUser().getAccountStatus() == AccountStatus.ACTIVE).toList();

        Map<Long, long[]> jobs = new HashMap<>();                 // professionalId → {assigned, completed}
        Map<Long, Map<String, Long>> completedByCategory = new HashMap<>();
        Map<Long, Map<String, Long>> assignedByCategory = new HashMap<>();
        for (JobCount j : bookingRepository.jobCounts(w.start(), w.end(), new Filter(categoryId, null, null))) {
            boolean done = j.type() == TimelineEventType.COMPLETED;
            jobs.computeIfAbsent(j.professionalId(), k -> new long[2])[done ? 1 : 0] += j.count();
            String category = j.parentName() != null ? j.parentName() : j.categoryName();
            if (category != null) {
                (done ? completedByCategory : assignedByCategory)
                        .computeIfAbsent(j.professionalId(), k -> new HashMap<>()).merge(category, j.count(), Long::sum);
            }
        }
        Map<Long, Long> declines = new HashMap<>();
        for (BookingAssignmentDecline d : declineRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(w.start(), w.end())) {
            declines.merge(d.getProfessional().getId(), 1L, Long::sum);
        }

        List<ProfessionalLeaderboardResponse.Row> rows = new ArrayList<>();
        for (ProfessionalProfile p : active) {
            Long id = p.getUser().getId();
            if (city != null && !city.isBlank() && !city.trim().equalsIgnoreCase(p.getCity())) {
                continue;
            }
            long[] counts = jobs.getOrDefault(id, new long[2]);
            if (categoryId != null && counts[0] + counts[1] == 0) {
                continue;
            }
            long declined = declines.getOrDefault(id, 0L);
            long assigned = counts[0] + (categoryId == null ? declined : 0);
            BigDecimal completion = assigned == 0 ? null : percent(Math.min(counts[1], assigned), assigned);
            String primary = topKey(completedByCategory.get(id));
            if (primary == null) {
                primary = topKey(assignedByCategory.get(id));
            }
            if (primary == null) {
                primary = p.getSpecialization();
            }
            rows.add(new ProfessionalLeaderboardResponse.Row(id, p.getUser().getFullName(), primary, p.getCity(),
                    p.getAverageRating(), p.getRatingCount(), counts[1], assigned, completion, declined));
        }

        Comparator<ProfessionalLeaderboardResponse.Row> primaryOrder = switch (sort) {
            case "completionRate" -> Comparator.comparing(ProfessionalLeaderboardResponse.Row::completionRate,
                    Comparator.nullsFirst(Comparator.<BigDecimal>naturalOrder()));
            case "jobsCompleted" -> Comparator.comparingLong(ProfessionalLeaderboardResponse.Row::jobsCompleted);
            default -> Comparator.comparing(ProfessionalLeaderboardResponse.Row::rating,
                    Comparator.nullsFirst(Comparator.<BigDecimal>naturalOrder()));
        };
        // a missing rating / completion rate sorts to the bottom whichever way round it is sorted
        Comparator<ProfessionalLeaderboardResponse.Row> missingLast = Comparator.comparing(r ->
                "rating".equals(sort) ? r.rating() == null : "completionRate".equals(sort) && r.completionRate() == null);
        rows.sort(missingLast
                .thenComparing(ascending ? primaryOrder : primaryOrder.reversed())
                .thenComparing(Comparator.comparingLong(ProfessionalLeaderboardResponse.Row::jobsCompleted).reversed())
                .thenComparing(ProfessionalLeaderboardResponse.Row::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        int fromIndex = (int) Math.min((long) safePage * safeSize, rows.size());
        List<ProfessionalLeaderboardResponse.Row> content = new ArrayList<>(
                rows.subList(fromIndex, Math.min(fromIndex + safeSize, rows.size())));
        int totalPages = (int) Math.ceil(rows.size() / (double) safeSize);
        return new ProfessionalLeaderboardResponse(content, safePage, safeSize, rows.size(), totalPages,
                safePage >= totalPages - 1, active.size());
    }

    private static String topKey(Map<String, Long> counts) {
        if (counts == null || counts.isEmpty()) {
            return null;
        }
        return counts.entrySet().stream()
                .max(Map.Entry.<String, Long>comparingByValue().thenComparing(Map.Entry.<String, Long>comparingByKey().reversed()))
                .map(Map.Entry::getKey).orElse(null);
    }

    // ---- tier 2 -------------------------------------------------------------------------------------

    @Cacheable(cacheNames = "adminReports", key = "'trend|' + #from + '|' + #to + '|' + #zone + '|' + #categoryId + '|' + #city + '|' + #requestType")
    @Transactional(readOnly = true)
    public ReportTrendResponse trend(LocalDate from, LocalDate to, String zone, Long categoryId, String city, RequestType requestType) {
        ReportWindow w = ReportWindow.of(from, to, zone, Instant.now());
        Filter filter = new Filter(categoryId, city, requestType);
        boolean weekly = w.days() > WEEKLY_AFTER_DAYS;
        ZoneId zoneId = w.zone();

        Map<LocalDate, long[]> counts = new TreeMap<>();
        Map<LocalDate, BigDecimal> quoted = new HashMap<>();
        for (BookingFact f : bookingRepository.bookingFacts(w.start(), w.end(), filter)) {
            counts.computeIfAbsent(bucket(f.createdAt(), zoneId, weekly), k -> new long[3])[0]++;
        }
        for (EventFact e : bookingRepository.eventFacts(List.of(TimelineEventType.COMPLETED, TimelineEventType.CANCELLED),
                w.start(), w.end(), filter)) {
            counts.computeIfAbsent(bucket(e.at(), zoneId, weekly), k -> new long[3])[e.type() == TimelineEventType.COMPLETED ? 1 : 2]++;
        }
        for (QuotationFact q : bookingRepository.quotationFacts(w.start(), w.end(), filter)) {
            quoted.merge(bucket(q.sentAt(), zoneId, weekly), q.amount(), BigDecimal::add);
        }

        List<ReportTrendResponse.Point> points = new ArrayList<>();
        LocalDate first = weekly ? w.from().with(DayOfWeek.MONDAY) : w.from();
        for (LocalDate d = first; !d.isAfter(w.to()); d = d.plusDays(weekly ? 7 : 1)) {
            long[] c = counts.getOrDefault(d, new long[3]);
            points.add(new ReportTrendResponse.Point(d, c[0], c[1], c[2], quoted.getOrDefault(d, BigDecimal.ZERO)));
        }
        return new ReportTrendResponse(weekly ? "WEEK" : "DAY", points);
    }

    private static LocalDate bucket(Instant at, ZoneId zone, boolean weekly) {
        LocalDate day = at.atZone(zone).toLocalDate();
        return weekly ? day.with(DayOfWeek.MONDAY) : day;
    }

    @Cacheable(cacheNames = "adminReports", key = "'heatmap|' + #from + '|' + #to + '|' + #zone + '|' + #categoryId + '|' + #city + '|' + #requestType")
    @Transactional(readOnly = true)
    public DemandHeatmapResponse demandHeatmap(LocalDate from, LocalDate to, String zone, Long categoryId, String city,
                                               RequestType requestType) {
        ReportWindow w = ReportWindow.of(from, to, zone, Instant.now());
        long[][] grid = new long[7][24];
        List<BookingFact> facts = bookingRepository.bookingFacts(w.start(), w.end(), new Filter(categoryId, city, requestType));
        for (BookingFact f : facts) {
            var local = f.createdAt().atZone(w.zone());
            grid[local.getDayOfWeek().getValue() - 1][local.getHour()]++;
        }
        long max = 0;
        List<DemandHeatmapResponse.Row> rows = new ArrayList<>();
        for (int day = 0; day < 7; day++) {
            List<Long> hours = new ArrayList<>();
            for (int hour = 0; hour < 24; hour++) {
                hours.add(grid[day][hour]);
                max = Math.max(max, grid[day][hour]);
            }
            rows.add(new DemandHeatmapResponse.Row(DayOfWeek.of(day + 1).getDisplayName(TextStyle.FULL, Locale.ENGLISH), hours));
        }
        return new DemandHeatmapResponse(facts.size(), max, rows);
    }

    @Cacheable(cacheNames = "adminReports", key = "'quotationFunnel|' + #from + '|' + #to + '|' + #zone + '|' + #categoryId + '|' + #city + '|' + #requestType")
    @Transactional(readOnly = true)
    public QuotationFunnelResponse quotationFunnel(LocalDate from, LocalDate to, String zone, Long categoryId, String city,
                                                   RequestType requestType) {
        Instant now = Instant.now();
        return quotationFunnel(ReportWindow.of(from, to, zone, now), new Filter(categoryId, city, requestType), now);
    }

    QuotationFunnelResponse quotationFunnel(ReportWindow w, Filter filter, Instant now) {
        List<QuotationFact> quotations = bookingRepository.quotationFacts(w.start(), w.end(), filter);
        long viewed = quotations.stream().filter(q -> q.viewedAt() != null).count();
        long accepted = quotations.stream().filter(q -> q.status() == QuotationStatus.ACCEPTED).count();
        long rejected = quotations.stream().filter(q -> q.status() == QuotationStatus.REJECTED).count();
        long expired = quotations.stream().filter(q -> expired(q, now)).count();
        long awaiting = quotations.stream().filter(q -> q.status() == QuotationStatus.SENT && !expired(q, now)).count();
        List<Double> hours = quotations.stream()
                .filter(q -> (q.status() == QuotationStatus.ACCEPTED || q.status() == QuotationStatus.REJECTED)
                        && q.decidedAt() != null && !q.decidedAt().isBefore(q.sentAt()))
                .map(q -> Duration.between(q.sentAt(), q.decidedAt()).toMinutes() / 60.0).toList();
        return new QuotationFunnelResponse(quotations.size(), viewed, accepted, rejected, expired, awaiting,
                acceptanceRate(quotations, now), median(hours), hours.size());
    }

    @Cacheable(cacheNames = "adminReports", key = "'urgent|' + #from + '|' + #to + '|' + #zone + '|' + #categoryId + '|' + #city + '|' + #requestType")
    @Transactional(readOnly = true)
    public UrgentReportResponse urgent(LocalDate from, LocalDate to, String zone, Long categoryId, String city, RequestType requestType) {
        ReportWindow w = ReportWindow.of(from, to, zone, Instant.now());
        Filter filter = new Filter(categoryId, city, requestType);
        List<BookingFact> facts = bookingRepository.bookingFacts(w.start(), w.end(), filter);
        Funnel funnel = funnelOf(facts, bookingRepository.milestones(w.start(), w.end(), filter));

        List<BookingFact> urgent = facts.stream().filter(BookingFact::urgent).toList();
        List<BookingFact> normal = facts.stream().filter(f -> !f.urgent()).toList();
        return new UrgentReportResponse(facts.size(), urgent.size(), percent(urgent.size(), facts.size()),
                group(urgent, funnel), group(normal, funnel));
    }

    private static UrgentReportResponse.Group group(List<BookingFact> facts, Funnel funnel) {
        List<Double> minutes = facts.stream().map(f -> funnel.assignMinutes.get(f.id())).filter(Objects::nonNull).toList();
        return new UrgentReportResponse.Group(facts.size(), minutes.size(), median(minutes));
    }

    // ---- maths --------------------------------------------------------------------------------------

    /** {@code part / whole} as a percent with one decimal, or null when there is nothing to divide. */
    static BigDecimal percent(long part, long whole) {
        return whole == 0 ? null : BigDecimal.valueOf(part * 100.0 / whole).setScale(1, RoundingMode.HALF_UP);
    }

    /** The middle value (the mean of the two middle ones for an even count), one decimal; null when empty. */
    static BigDecimal median(Collection<Double> values) {
        if (values.isEmpty()) {
            return null;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        double m = n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
        return BigDecimal.valueOf(m).setScale(1, RoundingMode.HALF_UP);
    }
}
