package com.velora.backend.service.quotation;

import com.velora.backend.aspect.Audited;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.dto.quotation.AdminQuotationFilter;
import com.velora.backend.dto.quotation.AdminQuotationResponse;
import com.velora.backend.dto.quotation.AdminQuotationStatsResponse;
import com.velora.backend.dto.quotation.QuotationDisplayStatus;
import com.velora.backend.dto.quotation.QuotationLineItemResponse;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.RateLimitExceededException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.service.notification.NotificationService;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The admin's view of quotations. Built in memory like the customer screens: every quotation is loaded with its
 * people in one query, its sent/answered times come from one timeline query, and filtering, sorting and paging
 * happen here. Comfortable well into the thousands of quotations.
 */
@Service
@RequiredArgsConstructor
public class AdminQuotationService {

    static final int DEFAULT_UNANSWERED_DAYS = 3;
    /** One reminder per quotation per day: a nudge, not a barrage. */
    static final Duration REMINDER_COOLDOWN = Duration.ofHours(24);

    private static final Set<TimelineEventType> QUOTATION_EVENTS = Set.of(
            TimelineEventType.QUOTATION_SENT, TimelineEventType.QUOTATION_ACCEPTED, TimelineEventType.QUOTATION_REJECTED);
    private static final Pattern QUOTATION_REF = Pattern.compile("^qt-?(\\d+)$");
    private static final Pattern BOOKING_REF = Pattern.compile("^grv-?(\\d+)$");

    private final QuotationRepository quotationRepository;
    private final BookingTimelineEventRepository timelineEventRepository;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public PageResponse<AdminQuotationResponse> list(AdminQuotationFilter filter, int page, int size) {
        return list(filter, page, size, Instant.now());
    }

    PageResponse<AdminQuotationResponse> list(AdminQuotationFilter filter, int page, int size, Instant now) {
        int unansweredDays = filter.unansweredDays() == null ? DEFAULT_UNANSWERED_DAYS : Math.max(filter.unansweredDays(), 0);
        ZoneId zone = parseZone(filter.zone());
        Instant createdFrom = filter.from() == null ? null : filter.from().atStartOfDay(zone).toInstant();
        Instant createdBefore = filter.to() == null ? null : filter.to().plusDays(1).atStartOfDay(zone).toInstant();

        List<AdminQuotationResponse> matching = loadAll(now, unansweredDays).stream()
                .filter(row -> filter.status() == null || row.displayStatus() == filter.status())
                .filter(row -> !filter.unanswered() || row.unanswered())
                .filter(row -> filter.professionalId() == null || filter.professionalId().equals(row.professionalId()))
                .filter(row -> filter.customerId() == null || filter.customerId().equals(row.customerId()))
                .filter(row -> filter.bookingId() == null || filter.bookingId().equals(row.bookingId()))
                .filter(row -> createdFrom == null || (row.createdAt() != null && !row.createdAt().isBefore(createdFrom)))
                .filter(row -> createdBefore == null || (row.createdAt() != null && row.createdAt().isBefore(createdBefore)))
                .filter(row -> matchesSearch(row, filter.search()))
                .sorted(comparator(filter))
                .toList();

        int from = Math.min(page * size, matching.size());
        int to = Math.min(from + size, matching.size());
        int totalPages = (int) Math.ceil(matching.size() / (double) size);
        return new PageResponse<>(matching.subList(from, to), page, size, matching.size(), totalPages,
                page + 1 >= totalPages);
    }

    @Transactional(readOnly = true)
    public AdminQuotationStatsResponse stats(String zone, LocalDate from, LocalDate to, Integer unansweredDays) {
        return stats(zone, from, to, unansweredDays, Instant.now());
    }

    AdminQuotationStatsResponse stats(String zone, LocalDate from, LocalDate to, Integer unansweredDaysParam, Instant now) {
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException("Give both 'from' and 'to', or neither");
        }
        if (from != null && to.isBefore(from)) {
            throw new IllegalArgumentException("'to' must not be before 'from'");
        }
        int unansweredDays = unansweredDaysParam == null ? DEFAULT_UNANSWERED_DAYS : Math.max(unansweredDaysParam, 0);
        ZoneId zoneId = parseZone(zone);
        List<AdminQuotationResponse> all = loadAll(now, unansweredDays);

        Instant start = from == null ? null : from.atStartOfDay(zoneId).toInstant();
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay(zoneId).toInstant();
        List<AdminQuotationResponse> inWindow = all.stream().filter(row -> within(row.createdAt(), start, end)).toList();

        BigDecimal acceptancePrev = null;
        if (from != null) {
            long days = Duration.between(start, end).toDays();
            Instant prevStart = from.minusDays(days).atStartOfDay(zoneId).toInstant();
            acceptancePrev = acceptanceRate(all.stream().filter(row -> within(row.createdAt(), prevStart, start)).toList());
        }

        List<AdminQuotationResponse> offered = inWindow.stream()
                .filter(row -> row.displayStatus() != QuotationDisplayStatus.DRAFT).toList();
        BigDecimal quoted = offered.stream().map(AdminQuotationResponse::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal average = offered.isEmpty() ? BigDecimal.ZERO
                : quoted.divide(BigDecimal.valueOf(offered.size()), 2, RoundingMode.HALF_UP);

        Map<QuotationDisplayStatus, Long> byStatus = new EnumMap<>(QuotationDisplayStatus.class);
        for (QuotationDisplayStatus status : QuotationDisplayStatus.values()) {
            byStatus.put(status, 0L);
        }
        inWindow.forEach(row -> byStatus.merge(row.displayStatus(), 1L, Long::sum));

        return new AdminQuotationStatsResponse(from, to, quoted, offered.size(), average,
                acceptanceRate(inWindow), acceptancePrev,
                all.stream().filter(AdminQuotationResponse::unanswered).count(), unansweredDays, byStatus);
    }

    @Transactional(readOnly = true)
    public AdminQuotationResponse get(Long quotationId) {
        return toDetail(findQuotation(quotationId), Instant.now());
    }

    /**
     * Nudge the customer about a quotation they have not answered. Only a SENT quotation (expired ones included -
     * the customer can still accept those) and at most one reminder a day, so a double click or two admins
     * cannot spam the customer.
     */
    @Transactional
    @Audited(action = AuditAction.QUOTATION_REMINDER, targetType = "QUOTATION", targetIdArg = 0, summary = "Sent a reminder for quotation #{0}")
    public AdminQuotationResponse sendReminder(Long quotationId) {
        return sendReminder(quotationId, Instant.now());
    }

    AdminQuotationResponse sendReminder(Long quotationId, Instant now) {
        Quotation quotation = findQuotation(quotationId);
        if (quotation.getStatus() != QuotationStatus.SENT) {
            throw new InvalidStateTransitionException("Only a quotation waiting for the customer's answer can be followed up");
        }
        Instant last = quotation.getLastReminderAt();
        if (last != null && now.isBefore(last.plus(REMINDER_COOLDOWN))) {
            throw new RateLimitExceededException("A reminder was already sent for this quotation in the last 24 hours");
        }

        Booking booking = quotation.getBooking();
        String from = booking.getProfessional() != null ? booking.getProfessional().getFullName() : "Your professional";
        // Same notification type as the original "quotation received", so the customer app already knows how to show it.
        notificationService.create(booking.getCustomer(), NotificationType.QUOTATION_SENT,
                "Reminder: your quotation is waiting",
                from + " is waiting for your reply to the quotation for your request.",
                booking.getId());

        quotation.setLastReminderAt(now);
        quotationRepository.save(quotation);
        return toDetail(quotation, now);
    }

    // ---------------------------------------------------------------------------------------------

    private Quotation findQuotation(Long quotationId) {
        return quotationRepository.findById(quotationId)
                .orElseThrow(() -> new ResourceNotFoundException("Quotation not found: " + quotationId));
    }

    private AdminQuotationResponse toDetail(Quotation quotation, Instant now) {
        Instant[] times = timesOf(timelineEventRepository.findByBookingIdOrderByCreatedAtAsc(quotation.getBooking().getId()));
        return toResponse(quotation, times[0], times[1], now, DEFAULT_UNANSWERED_DAYS, true);
    }

    /** Every quotation as a row, with sent/answered times from one timeline query. */
    private List<AdminQuotationResponse> loadAll(Instant now, int unansweredDays) {
        Map<Long, Instant> sentAt = new HashMap<>();
        Map<Long, Instant> respondedAt = new HashMap<>();
        for (BookingTimelineEvent event : timelineEventRepository.findByEventTypeIn(QUOTATION_EVENTS)) {
            Map<Long, Instant> target = event.getEventType() == TimelineEventType.QUOTATION_SENT ? sentAt : respondedAt;
            target.merge(event.getBooking().getId(), event.getCreatedAt(), (a, b) -> a.isAfter(b) ? a : b);
        }
        List<AdminQuotationResponse> rows = new ArrayList<>();
        for (Quotation quotation : quotationRepository.findAllByOrderByIdDesc()) {
            Long bookingId = quotation.getBooking().getId();
            rows.add(toResponse(quotation, sentAt.get(bookingId), respondedAt.get(bookingId), now, unansweredDays, false));
        }
        return rows;
    }

    /** [sentAt, respondedAt] from one booking's timeline, taking the latest of each. */
    private static Instant[] timesOf(List<BookingTimelineEvent> events) {
        Instant sent = null;
        Instant responded = null;
        for (BookingTimelineEvent event : events) {
            if (event.getEventType() == TimelineEventType.QUOTATION_SENT) {
                sent = event.getCreatedAt();
            } else if (event.getEventType() == TimelineEventType.QUOTATION_ACCEPTED
                    || event.getEventType() == TimelineEventType.QUOTATION_REJECTED) {
                responded = event.getCreatedAt();
            }
        }
        return new Instant[] {sent, responded};
    }

    private AdminQuotationResponse toResponse(Quotation quotation, Instant sentAt, Instant respondedAt, Instant now,
                                              int unansweredDays, boolean detail) {
        Booking booking = quotation.getBooking();
        User customer = booking.getCustomer();
        User professional = booking.getProfessional();

        QuotationDisplayStatus display = displayStatusOf(quotation, now);
        boolean waiting = display == QuotationDisplayStatus.SENT || display == QuotationDisplayStatus.EXPIRED;
        Long daysSinceSent = waiting && sentAt != null ? Duration.between(sentAt, now).toDays() : null;
        boolean unanswered = display == QuotationDisplayStatus.SENT && daysSinceSent != null && daysSinceSent >= unansweredDays;

        List<QuotationLineItemResponse> lineItems = null;
        BigDecimal rating = null;
        String specialization = null;
        if (detail) {
            lineItems = quotation.getLineItems().stream()
                    .map(item -> new QuotationLineItemResponse(item.getId(), item.getDescription(), item.getQuantity(),
                            item.getUnit(), item.getUnitPrice(), item.getAmount()))
                    .toList();
            ProfessionalProfile profile = professional == null ? null : professional.getProfessionalProfile();
            if (profile != null) {
                rating = profile.getAverageRating();
                specialization = profile.getSpecialization();
            }
        }

        return new AdminQuotationResponse(
                quotation.getId(), booking.getId(), quotation.getStatus(), display, quotation.getTotalAmount(),
                quotation.getCreatedAt(), sentAt, quotation.getViewedAt(), respondedAt, quotation.getValidUntil(),
                quotation.getLastReminderAt(), daysSinceSent, unanswered,
                customer.getId(), customer.getFullName(),
                professional == null ? null : professional.getId(),
                professional == null ? null : professional.getFullName(),
                booking.getCategory() == null ? null : booking.getCategory().getName(),
                booking.getLocation(), quotation.getRejectionReason(), quotation.getNotes(),
                lineItems, rating, specialization);
    }

    static QuotationDisplayStatus displayStatusOf(Quotation quotation, Instant now) {
        if (quotation.getStatus() == QuotationStatus.SENT && quotation.getValidUntil() != null
                && quotation.getValidUntil().isBefore(now)) {
            return QuotationDisplayStatus.EXPIRED;
        }
        return QuotationDisplayStatus.valueOf(quotation.getStatus().name());
    }

    /** Accepted over everything that has reached an outcome; null when nothing has. */
    private static BigDecimal acceptanceRate(List<AdminQuotationResponse> rows) {
        long accepted = rows.stream().filter(row -> row.displayStatus() == QuotationDisplayStatus.ACCEPTED).count();
        long decided = accepted
                + rows.stream().filter(row -> row.displayStatus() == QuotationDisplayStatus.REJECTED).count()
                + rows.stream().filter(row -> row.displayStatus() == QuotationDisplayStatus.EXPIRED).count();
        if (decided == 0) {
            return null;
        }
        return BigDecimal.valueOf(accepted * 100.0 / decided).setScale(1, RoundingMode.HALF_UP);
    }

    private static boolean matchesSearch(AdminQuotationResponse row, String search) {
        if (search == null || search.isBlank()) {
            return true;
        }
        String needle = search.trim().toLowerCase(Locale.ROOT);
        Matcher quotation = QUOTATION_REF.matcher(needle);
        if (quotation.matches()) {
            return row.id().toString().equals(stripZeros(quotation.group(1)));
        }
        Matcher booking = BOOKING_REF.matcher(needle);
        if (booking.matches()) {
            return row.bookingId().toString().equals(stripZeros(booking.group(1)));
        }
        if (needle.chars().allMatch(Character::isDigit)) {
            String id = stripZeros(needle);
            return row.id().toString().equals(id) || row.bookingId().toString().equals(id);
        }
        return contains(row.customerName(), needle) || contains(row.professionalName(), needle);
    }

    private static String stripZeros(String digits) {
        String stripped = digits.replaceFirst("^0+(?=\\d)", "");
        return stripped.isEmpty() ? "0" : stripped;
    }

    private static boolean contains(String haystack, String lowerNeedle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(lowerNeedle);
    }

    private static boolean within(Instant value, Instant from, Instant before) {
        if (value == null) {
            return false;
        }
        return (from == null || !value.isBefore(from)) && (before == null || value.isBefore(before));
    }

    private static Comparator<AdminQuotationResponse> comparator(AdminQuotationFilter filter) {
        String sortBy = filter.sortBy() == null ? "createdAt" : filter.sortBy();
        Comparator<AdminQuotationResponse> newestFirst = Comparator
                .comparing(AdminQuotationResponse::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AdminQuotationResponse::id, Comparator.reverseOrder());
        if ("unansweredFirst".equals(sortBy)) {
            // Unanswered ones first, the longest waiting at the top; everything else newest first.
            Comparator<AdminQuotationResponse> unansweredFirst = Comparator
                    .comparing((AdminQuotationResponse row) -> !row.unanswered())
                    .thenComparing(row -> row.unanswered() ? -(row.daysSinceSent() == null ? 0 : row.daysSinceSent()) : 0L);
            return unansweredFirst.thenComparing(newestFirst);
        }
        Comparator<AdminQuotationResponse> byField = switch (sortBy) {
            case "totalAmount" -> Comparator.comparing(AdminQuotationResponse::totalAmount);
            case "validUntil" -> Comparator.comparing(AdminQuotationResponse::validUntil, Comparator.nullsLast(Comparator.naturalOrder()));
            case "sentAt" -> Comparator.comparing(AdminQuotationResponse::sentAt, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> Comparator.comparing(AdminQuotationResponse::createdAt, Comparator.nullsLast(Comparator.naturalOrder()));
        };
        return (filter.ascending() ? byField : byField.reversed()).thenComparing(AdminQuotationResponse::id);
    }

    private static ZoneId parseZone(String zone) {
        try {
            return zone == null || zone.isBlank() ? ZoneId.of("UTC") : ZoneId.of(zone.trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + zone);
        }
    }
}
