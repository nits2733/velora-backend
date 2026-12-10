package com.velora.backend.service.user;

import com.velora.backend.aspect.Audited;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.dto.user.AdminCustomerFilter;
import com.velora.backend.dto.user.AdminCustomerResponse;
import com.velora.backend.dto.user.AdminCustomerStatsResponse;
import com.velora.backend.dto.user.CustomerSegment;
import com.velora.backend.dto.user.CustomerStatus;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.CustomerAdminProfile;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.review.ReviewRepository;
import com.velora.backend.repository.user.CustomerAdminProfileRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.auth.RefreshTokenService;
import com.velora.backend.util.PageResponse;
import com.velora.backend.util.Text;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the admin sees and does with customers. The list is built in memory: every customer is loaded with their
 * booking, spend, review and admin-profile figures from a handful of grouped queries, then filtered, sorted and
 * paged here. That keeps the repositories free of a different hand-written query per filter and is comfortably
 * fast into the low thousands of customers; past that, move the figures into a summary table.
 */
@Service
@RequiredArgsConstructor
public class AdminCustomerService {

    /** The "High value" pill when the caller does not say what high value means. */
    static final BigDecimal DEFAULT_HIGH_VALUE_SPEND = new BigDecimal("100000");

    /** Deleted accounts are anonymised to this domain (see {@code UserService.deleteAccount}) and are not customers any more. */
    private static final String DELETED_EMAIL_SUFFIX = "@deleted.invalid";

    private final UserRepository userRepository;
    private final CustomerAdminProfileRepository adminProfileRepository;
    private final BookingRepository bookingRepository;
    private final QuotationRepository quotationRepository;
    private final ReviewRepository reviewRepository;
    private final RefreshTokenService refreshTokenService;

    @Transactional(readOnly = true)
    public PageResponse<AdminCustomerResponse> list(AdminCustomerFilter filter, int page, int size) {
        List<AdminCustomerResponse> matching = build(activeCustomers()).stream()
                .filter(row -> matches(row, filter))
                .sorted(comparator(filter))
                .toList();

        int from = Math.min(page * size, matching.size());
        int to = Math.min(from + size, matching.size());
        int totalPages = (int) Math.ceil(matching.size() / (double) size);
        return new PageResponse<>(matching.subList(from, to), page, size, matching.size(), totalPages,
                page + 1 >= totalPages);
    }

    @Transactional(readOnly = true)
    public AdminCustomerResponse get(Long customerId) {
        return build(List.of(findCustomer(customerId))).get(0);
    }

    /** Several customers at once, in the order asked for; unknown ids and non-customers are left out. */
    @Transactional(readOnly = true)
    public List<AdminCustomerResponse> getMany(List<Long> customerIds) {
        Set<Long> wanted = new LinkedHashSet<>(customerIds);
        Map<Long, User> found = userRepository.findByIdIn(wanted).stream()
                .filter(user -> user.getRole() == Role.CUSTOMER)
                .collect(Collectors.toMap(User::getId, user -> user));
        List<User> ordered = wanted.stream().map(found::get).filter(Objects::nonNull).toList();
        return build(ordered);
    }

    @Transactional(readOnly = true)
    public AdminCustomerStatsResponse stats(String zone) {
        return stats(zone, Instant.now());
    }

    AdminCustomerStatsResponse stats(String zone, Instant now) {
        ZoneId zoneId = parseZone(zone);
        ZonedDateTime current = now.atZone(zoneId);
        ZonedDateTime monthStart = current.toLocalDate().withDayOfMonth(1).atStartOfDay(zoneId);
        ZonedDateTime nextMonthStart = monthStart.plusMonths(1);
        ZonedDateTime prevMonthStart = monthStart.minusMonths(1);
        // Same number of days into last month as we are into this one, never past the end of last month.
        Instant prevEnd = prevMonthStart.plus(Duration.between(monthStart, current)).toInstant();
        if (prevEnd.isAfter(monthStart.toInstant())) {
            prevEnd = monthStart.toInstant();
        }

        List<User> customers = activeCustomers();
        List<AdminCustomerResponse> rows = build(customers);
        Set<Long> customerIds = customers.stream().map(User::getId).collect(Collectors.toSet());

        long newThisMonth = customers.stream()
                .filter(user -> isWithin(user.getCreatedAt(), monthStart.toInstant(), nextMonthStart.toInstant()))
                .count();
        Instant prevStart = prevMonthStart.toInstant();
        Instant prevEndFinal = prevEnd;
        long newPrevMonth = customers.stream()
                .filter(user -> isWithin(user.getCreatedAt(), prevStart, prevEndFinal))
                .count();
        long activeThisMonth = bookingRepository
                .customerIdsWithBookingsBetween(monthStart.toInstant(), nextMonthStart.toInstant()).stream()
                .filter(customerIds::contains)
                .count();

        return new AdminCustomerStatsResponse(
                customers.size(),
                newThisMonth,
                newPrevMonth,
                activeThisMonth,
                rows.stream().filter(row -> row.bookingCount() >= 2).count(),
                rows.stream().filter(AdminCustomerResponse::flagged).count(),
                rows.stream().filter(row -> row.status() == CustomerStatus.SUSPENDED).count());
    }

    /** Saves the admin's private note; an empty note clears it. */
    @Transactional
    @Audited(action = AuditAction.CUSTOMER_NOTE, targetType = "CUSTOMER", targetIdArg = 0, summary = "Edited the note on customer #{0}")
    public AdminCustomerResponse setNote(Long customerId, String note) {
        User customer = findCustomer(customerId);
        CustomerAdminProfile profile = profileFor(customer);
        String trimmed = Text.trimToNull(note);
        profile.setNote(trimmed);
        profile.setNoteUpdatedAt(trimmed == null ? null : Instant.now());
        adminProfileRepository.save(profile);
        return get(customerId);
    }

    /** Flag a customer for review (or clear the flag). A flag changes nothing the customer can see or do. */
    @Transactional
    @Audited(action = AuditAction.CUSTOMER_FLAG, targetType = "CUSTOMER", targetIdArg = 0, summary = "Set flagged={1} on customer #{0}")
    public AdminCustomerResponse setFlag(Long customerId, boolean flagged, String reason) {
        User customer = findCustomer(customerId);
        CustomerAdminProfile profile = profileFor(customer);
        profile.setFlagged(flagged);
        profile.setFlagReason(flagged ? Text.trimToNull(reason) : null);
        profile.setFlaggedAt(flagged ? Instant.now() : null);
        adminProfileRepository.save(profile);
        return get(customerId);
    }

    /**
     * Suspend or reinstate. A suspended customer cannot sign in, every session they hold is ended, and their
     * existing access token stops working at once. Open bookings are left alone - an admin cancels or
     * reassigns those deliberately.
     */
    @Transactional
    @Audited(action = AuditAction.CUSTOMER_STATUS, targetType = "CUSTOMER", targetIdArg = 0, summary = "Set customer #{0} to {1}")
    public AdminCustomerResponse setStatus(Long customerId, AccountStatus status, String reason) {
        User customer = findCustomer(customerId);
        if (customer.getAccountStatus() == status) {
            throw new InvalidStateTransitionException("This customer is already " + status);
        }
        String trimmed = Text.trimToNull(reason);
        if (status == AccountStatus.SUSPENDED && trimmed == null) {
            throw new IllegalArgumentException("A reason is required to suspend a customer");
        }

        customer.setAccountStatus(status);
        userRepository.save(customer);

        CustomerAdminProfile profile = profileFor(customer);
        boolean suspended = status == AccountStatus.SUSPENDED;
        profile.setSuspensionReason(suspended ? trimmed : null);
        profile.setSuspendedAt(suspended ? Instant.now() : null);
        adminProfileRepository.save(profile);

        if (suspended) {
            refreshTokenService.revokeAllForUser(customerId);
        }
        return get(customerId);
    }

    // ---------------------------------------------------------------------------------------------

    private List<User> activeCustomers() {
        return userRepository.findByRole(Role.CUSTOMER).stream()
                .filter(user -> user.getEmail() == null || !user.getEmail().endsWith(DELETED_EMAIL_SUFFIX))
                .toList();
    }

    private User findCustomer(Long customerId) {
        return userRepository.findById(customerId)
                .filter(candidate -> candidate.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));
    }

    private CustomerAdminProfile profileFor(User customer) {
        return adminProfileRepository.findByUserId(customer.getId())
                .orElseGet(() -> CustomerAdminProfile.builder().user(customer).build());
    }

    /** One row per user, all the figures fetched with a fixed number of queries however many users there are. */
    private List<AdminCustomerResponse> build(List<User> users) {
        if (users.isEmpty()) {
            return List.of();
        }
        List<Long> ids = users.stream().map(User::getId).toList();

        Map<Long, BookingRepository.CustomerBookingStats> bookings = new HashMap<>();
        bookingRepository.bookingStatsForCustomers(ids, BookingStatus.CANCELLED)
                .forEach(row -> bookings.put(row.getCustomerId(), row));
        Map<Long, String> city = new HashMap<>();
        bookingRepository.locationsForCustomers(ids)
                .forEach(row -> city.putIfAbsent(row.getCustomerId(), row.getLocation()));
        Map<Long, BigDecimal> spend = new HashMap<>();
        quotationRepository.spendForCustomers(ids, QuotationStatus.ACCEPTED, BookingStatus.CANCELLED)
                .forEach(row -> spend.put(row.getCustomerId(), row.getTotal()));
        Map<Long, Long> reviews = new HashMap<>();
        reviewRepository.reviewCountsForCustomers(ids).forEach(row -> reviews.put(row.getCustomerId(), row.getTotal()));
        Map<Long, CustomerAdminProfile> profiles = new HashMap<>();
        adminProfileRepository.findByUserIdIn(ids).forEach(profile -> profiles.put(profile.getUser().getId(), profile));

        return users.stream().map(user -> {
            BookingRepository.CustomerBookingStats stats = bookings.get(user.getId());
            CustomerAdminProfile profile = profiles.get(user.getId());
            boolean flagged = profile != null && profile.isFlagged();
            CustomerStatus status = user.getAccountStatus() == AccountStatus.SUSPENDED ? CustomerStatus.SUSPENDED
                    : flagged ? CustomerStatus.FLAGGED : CustomerStatus.ACTIVE;
            return new AdminCustomerResponse(
                    user.getId(), user.getFullName(), user.getEmail(), user.getPhone(), user.isEmailVerified(),
                    user.getCreatedAt(),
                    city.get(user.getId()),
                    stats == null ? 0 : stats.getTotal(),
                    stats == null || stats.getCancelled() == null ? 0 : stats.getCancelled(),
                    reviews.getOrDefault(user.getId(), 0L),
                    spend.getOrDefault(user.getId(), BigDecimal.ZERO),
                    stats == null ? null : stats.getLastAt(),
                    status,
                    flagged,
                    flagged ? profile.getFlagReason() : null,
                    profile == null ? null : profile.getSuspensionReason(),
                    profile == null ? null : profile.getNote(),
                    profile == null ? null : profile.getNoteUpdatedAt());
        }).toList();
    }

    private static boolean matches(AdminCustomerResponse row, AdminCustomerFilter filter) {
        if (hasText(filter.search())) {
            String needle = filter.search().trim().toLowerCase(Locale.ROOT);
            boolean hit = contains(row.fullName(), needle) || contains(row.email(), needle) || contains(row.phone(), needle);
            if (!hit) {
                return false;
            }
        }
        if (hasText(filter.city()) && !contains(row.city(), filter.city().trim().toLowerCase(Locale.ROOT))) {
            return false;
        }
        if (filter.status() != null && row.status() != filter.status()) {
            return false;
        }
        BigDecimal minSpend = filter.minSpend();
        if (filter.segment() == CustomerSegment.HIGH_VALUE && minSpend == null) {
            minSpend = DEFAULT_HIGH_VALUE_SPEND;
        }
        if (minSpend != null && row.totalSpend().compareTo(minSpend) < 0) {
            return false;
        }
        if (filter.minBookings() != null && row.bookingCount() < filter.minBookings()) {
            return false;
        }
        if (filter.segment() == CustomerSegment.REPEAT && row.bookingCount() < 2) {
            return false;
        }
        return filter.segment() != CustomerSegment.FLAGGED || row.flagged();
    }

    private static Comparator<AdminCustomerResponse> comparator(AdminCustomerFilter filter) {
        String sortBy = filter.sortBy() == null ? "createdAt" : filter.sortBy();
        Comparator<AdminCustomerResponse> byField = switch (sortBy) {
            case "fullName" -> Comparator.comparing(row -> row.fullName().toLowerCase(Locale.ROOT));
            case "bookingCount" -> Comparator.comparingLong(AdminCustomerResponse::bookingCount);
            case "totalSpend" -> Comparator.comparing(AdminCustomerResponse::totalSpend);
            case "lastBookingAt" -> Comparator.comparing(AdminCustomerResponse::lastBookingAt,
                    Comparator.nullsFirst(Comparator.naturalOrder()));
            default -> Comparator.comparing(AdminCustomerResponse::createdAt,
                    Comparator.nullsFirst(Comparator.naturalOrder()));
        };
        Comparator<AdminCustomerResponse> ordered = filter.ascending() ? byField : byField.reversed();
        // id breaks ties so paging never repeats or skips customers that share a value.
        return ordered.thenComparing(AdminCustomerResponse::id);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean contains(String haystack, String lowerNeedle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(lowerNeedle);
    }

    private static boolean isWithin(Instant value, Instant from, Instant before) {
        return value != null && !value.isBefore(from) && value.isBefore(before);
    }

    private static ZoneId parseZone(String zone) {
        try {
            return zone == null || zone.isBlank() ? ZoneId.of("UTC") : ZoneId.of(zone.trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + zone);
        }
    }
}
