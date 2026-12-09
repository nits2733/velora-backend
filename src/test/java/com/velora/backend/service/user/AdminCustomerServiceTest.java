package com.velora.backend.service.user;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AdminCustomerServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private CustomerAdminProfileRepository adminProfileRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private QuotationRepository quotationRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private RefreshTokenService refreshTokenService;

    private AdminCustomerService service;

    // What the aggregate queries "return": tests add rows here.
    private final List<User> users = new ArrayList<>();
    private final List<BookingRepository.CustomerBookingStats> bookingStats = new ArrayList<>();
    private final List<BookingRepository.CustomerLocation> locations = new ArrayList<>();
    private final List<QuotationRepository.CustomerSpend> spends = new ArrayList<>();
    private final List<ReviewRepository.CustomerReviewCount> reviewCounts = new ArrayList<>();
    private final List<CustomerAdminProfile> profiles = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new AdminCustomerService(userRepository, adminProfileRepository, bookingRepository,
                quotationRepository, reviewRepository, refreshTokenService);
        lenient().when(userRepository.findByRole(Role.CUSTOMER)).thenReturn(users);
        lenient().when(bookingRepository.bookingStatsForCustomers(anyCollection(), eq(BookingStatus.CANCELLED)))
                .thenReturn(bookingStats);
        lenient().when(bookingRepository.locationsForCustomers(anyCollection())).thenReturn(locations);
        lenient().when(quotationRepository.spendForCustomers(anyCollection(), eq(QuotationStatus.ACCEPTED),
                eq(BookingStatus.CANCELLED))).thenReturn(spends);
        lenient().when(reviewRepository.reviewCountsForCustomers(anyCollection())).thenReturn(reviewCounts);
        lenient().when(adminProfileRepository.findByUserIdIn(anyCollection())).thenReturn(profiles);
        lenient().when(adminProfileRepository.save(any(CustomerAdminProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // --- fixtures -----------------------------------------------------------------------------

    private User customer(long id, String name, String createdAt) {
        User user = User.builder().id(id).fullName(name)
                .email(name.toLowerCase().replace(' ', '.') + "@example.com")
                .phone("+9198" + String.format("%08d", id)).role(Role.CUSTOMER).emailVerified(true)
                .createdAt(Instant.parse(createdAt)).build();
        users.add(user);
        lenient().when(userRepository.findById(id)).thenReturn(Optional.of(user));
        return user;
    }

    private void booked(long customerId, long total, long cancelled, String lastAt) {
        bookingStats.add(new BookingRepository.CustomerBookingStats() {
            @Override public Long getCustomerId() { return customerId; }
            @Override public long getTotal() { return total; }
            @Override public Long getCancelled() { return cancelled; }
            @Override public Instant getLastAt() { return Instant.parse(lastAt); }
        });
    }

    private void spent(long customerId, String total) {
        spends.add(new QuotationRepository.CustomerSpend() {
            @Override public Long getCustomerId() { return customerId; }
            @Override public BigDecimal getTotal() { return new BigDecimal(total); }
        });
    }

    private void livedIn(long customerId, String location) {
        locations.add(new BookingRepository.CustomerLocation() {
            @Override public Long getCustomerId() { return customerId; }
            @Override public String getLocation() { return location; }
        });
    }

    private void reviewed(long customerId, long count) {
        reviewCounts.add(new ReviewRepository.CustomerReviewCount() {
            @Override public Long getCustomerId() { return customerId; }
            @Override public long getTotal() { return count; }
        });
    }

    private CustomerAdminProfile flagged(User user) {
        CustomerAdminProfile profile = CustomerAdminProfile.builder().user(user).flagged(true)
                .flagReason("Repeated cancellations").build();
        profiles.add(profile);
        return profile;
    }

    private static AdminCustomerFilter noFilter() {
        return filter(null, null, null, null, null, null);
    }

    private static AdminCustomerFilter filter(String search, String city, CustomerStatus status,
                                              CustomerSegment segment, BigDecimal minSpend, Integer minBookings) {
        return new AdminCustomerFilter(search, city, status, segment, minSpend, minBookings, null, false);
    }

    private List<Long> idsOf(AdminCustomerFilter filter) {
        return service.list(filter, 0, 50).content().stream().map(AdminCustomerResponse::id).toList();
    }

    // --- the figures on a row -----------------------------------------------------------------

    @Test
    void aRowCarriesBookingSpendReviewAndCityFigures() {
        customer(1, "Palak Goyal", "2026-10-01T00:00:00Z");
        booked(1, 5, 1, "2026-12-01T10:00:00Z");
        spent(1, "142500.00");
        reviewed(1, 3);
        livedIn(1, "Pune");      // newest first, so this is the latest booking's location
        livedIn(1, "Mumbai");

        AdminCustomerResponse row = service.get(1L);

        assertThat(row.bookingCount()).isEqualTo(5);
        assertThat(row.cancellationCount()).isEqualTo(1);
        assertThat(row.reviewCount()).isEqualTo(3);
        assertThat(row.totalSpend()).isEqualByComparingTo("142500");
        assertThat(row.lastBookingAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
        assertThat(row.city()).isEqualTo("Pune");
        assertThat(row.status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(row.emailVerified()).isTrue();
    }

    @Test
    void aCustomerWhoNeverBookedHasZerosAndNoCity() {
        customer(2, "New Person", "2026-12-01T00:00:00Z");

        AdminCustomerResponse row = service.get(2L);

        assertThat(row.bookingCount()).isZero();
        assertThat(row.cancellationCount()).isZero();
        assertThat(row.reviewCount()).isZero();
        assertThat(row.totalSpend()).isEqualByComparingTo("0");
        assertThat(row.lastBookingAt()).isNull();
        assertThat(row.city()).isNull();
    }

    @Test
    void suspendedOutranksFlaggedWhichOutranksActive() {
        User flaggedUser = customer(1, "Flagged One", "2026-10-01T00:00:00Z");
        User suspendedUser = customer(2, "Suspended One", "2026-10-02T00:00:00Z");
        customer(3, "Fine One", "2026-10-03T00:00:00Z");
        flagged(flaggedUser);
        flagged(suspendedUser);
        suspendedUser.setAccountStatus(AccountStatus.SUSPENDED);

        List<AdminCustomerResponse> rows = service.list(noFilter(), 0, 50).content();

        assertThat(rows).extracting(AdminCustomerResponse::id, AdminCustomerResponse::status).containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple(1L, CustomerStatus.FLAGGED),
                org.assertj.core.groups.Tuple.tuple(2L, CustomerStatus.SUSPENDED),
                org.assertj.core.groups.Tuple.tuple(3L, CustomerStatus.ACTIVE));
        assertThat(rows.stream().filter(r -> r.id() == 1).findFirst().orElseThrow().flagReason())
                .isEqualTo("Repeated cancellations");
    }

    @Test
    void deletedAccountsAreNotCustomersAnyMore() {
        customer(1, "Real Person", "2026-10-01T00:00:00Z");
        users.add(User.builder().id(9L).fullName("Deleted user").email("deleted-9@deleted.invalid")
                .role(Role.CUSTOMER).createdAt(Instant.parse("2026-10-02T00:00:00Z")).build());

        assertThat(idsOf(noFilter())).containsExactly(1L);
    }

    // --- filters -------------------------------------------------------------------------------

    @Test
    void searchMatchesNameEmailAndPhone() {
        customer(1, "Palak Goyal", "2026-10-01T00:00:00Z");
        customer(2, "Rohan Mehta", "2026-10-02T00:00:00Z");

        assertThat(idsOf(filter("PALAK", null, null, null, null, null))).containsExactly(1L);
        assertThat(idsOf(filter("rohan.mehta@", null, null, null, null, null))).containsExactly(2L);
        assertThat(idsOf(filter("00000002", null, null, null, null, null))).containsExactly(2L);
        assertThat(idsOf(filter("nobody", null, null, null, null, null))).isEmpty();
    }

    @Test
    void cityMatchesTheLatestBookingLocationIgnoringCase() {
        customer(1, "Palak Goyal", "2026-10-01T00:00:00Z");
        customer(2, "Rohan Mehta", "2026-10-02T00:00:00Z");
        livedIn(1, "Pune, Kothrud");
        livedIn(2, "Mumbai");

        assertThat(idsOf(filter(null, "pune", null, null, null, null))).containsExactly(1L);
    }

    @Test
    void segmentsRepeatHighValueAndFlagged() {
        User a = customer(1, "A Repeat", "2026-10-01T00:00:00Z");
        customer(2, "B Big", "2026-10-02T00:00:00Z");
        customer(3, "C Plain", "2026-10-03T00:00:00Z");
        booked(1, 2, 0, "2026-11-01T00:00:00Z");
        booked(2, 1, 0, "2026-11-01T00:00:00Z");
        booked(3, 1, 0, "2026-11-01T00:00:00Z");
        spent(1, "40000");
        spent(2, "150000");
        flagged(a);

        assertThat(idsOf(filter(null, null, null, CustomerSegment.REPEAT, null, null))).containsExactly(1L);
        assertThat(idsOf(filter(null, null, null, CustomerSegment.FLAGGED, null, null))).containsExactly(1L);
        assertThat(idsOf(filter(null, null, null, CustomerSegment.HIGH_VALUE, null, null)))
                .as("default threshold is 100000").containsExactly(2L);
        assertThat(idsOf(filter(null, null, null, CustomerSegment.HIGH_VALUE, new BigDecimal("30000"), null)))
                .as("an explicit minSpend replaces the default").containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void minSpendAndMinBookingsWorkWithoutASegment() {
        customer(1, "A", "2026-10-01T00:00:00Z");
        customer(2, "B", "2026-10-02T00:00:00Z");
        booked(1, 6, 0, "2026-11-01T00:00:00Z");
        booked(2, 2, 0, "2026-11-01T00:00:00Z");
        spent(1, "1000");
        spent(2, "90000");

        assertThat(idsOf(filter(null, null, null, null, null, 5))).containsExactly(1L);
        assertThat(idsOf(filter(null, null, null, null, new BigDecimal("50000"), null))).containsExactly(2L);
    }

    @Test
    void statusFilterUsesTheDerivedStatus() {
        User flaggedUser = customer(1, "A", "2026-10-01T00:00:00Z");
        User suspendedUser = customer(2, "B", "2026-10-02T00:00:00Z");
        customer(3, "C", "2026-10-03T00:00:00Z");
        flagged(flaggedUser);
        suspendedUser.setAccountStatus(AccountStatus.SUSPENDED);

        assertThat(idsOf(filter(null, null, CustomerStatus.FLAGGED, null, null, null))).containsExactly(1L);
        assertThat(idsOf(filter(null, null, CustomerStatus.SUSPENDED, null, null, null))).containsExactly(2L);
        assertThat(idsOf(filter(null, null, CustomerStatus.ACTIVE, null, null, null))).containsExactly(3L);
    }

    // --- sorting and paging ---------------------------------------------------------------------

    @Test
    void sortsBySpendFieldDirectionAndBreaksTiesById() {
        customer(1, "Carla", "2026-10-01T00:00:00Z");
        customer(2, "Anil", "2026-10-02T00:00:00Z");
        customer(3, "Bina", "2026-10-03T00:00:00Z");
        spent(1, "500");
        spent(2, "500");
        spent(3, "900");

        List<Long> bySpendDesc = service.list(
                new AdminCustomerFilter(null, null, null, null, null, null, "totalSpend", false), 0, 50)
                .content().stream().map(AdminCustomerResponse::id).toList();
        List<Long> byNameAsc = service.list(
                new AdminCustomerFilter(null, null, null, null, null, null, "fullName", true), 0, 50)
                .content().stream().map(AdminCustomerResponse::id).toList();
        List<Long> newestFirst = idsOf(noFilter());

        assertThat(bySpendDesc).containsExactly(3L, 1L, 2L);
        assertThat(byNameAsc).containsExactly(2L, 3L, 1L);
        assertThat(newestFirst).containsExactly(3L, 2L, 1L);
    }

    @Test
    void pagesReportTotalsAndTheLastPage() {
        for (int i = 1; i <= 5; i++) {
            customer(i, "Customer " + i, "2026-10-0" + i + "T00:00:00Z");
        }

        PageResponse<AdminCustomerResponse> second = service.list(noFilter(), 1, 2);
        PageResponse<AdminCustomerResponse> beyond = service.list(noFilter(), 9, 2);

        assertThat(second.content()).extracting(AdminCustomerResponse::id).containsExactly(3L, 2L);
        assertThat(second.totalElements()).isEqualTo(5);
        assertThat(second.totalPages()).isEqualTo(3);
        assertThat(second.last()).isFalse();
        assertThat(service.list(noFilter(), 2, 2).last()).isTrue();
        assertThat(beyond.content()).isEmpty();
        assertThat(beyond.totalElements()).isEqualTo(5);
    }

    // --- stats ---------------------------------------------------------------------------------

    @Test
    void statsCountNewActiveRepeatFlaggedAndSuspendedAndCompareLikeWithLike() {
        // "Now" is 15 Dec 2026, 10:00 IST: 14 days and 10 hours into the month in India.
        Instant now = Instant.parse("2026-12-15T04:30:00Z");
        customer(1, "New This Month", "2026-12-03T00:00:00Z");
        customer(2, "New This Month Too", "2026-12-10T00:00:00Z");
        customer(3, "Joined Early Last Month", "2026-11-05T00:00:00Z");   // inside the same-days window
        customer(4, "Joined Late Last Month", "2026-11-28T00:00:00Z");    // beyond it: not counted as prev-period
        User flaggedUser = customer(5, "Flagged", "2026-09-01T00:00:00Z");
        User suspendedUser = customer(6, "Suspended", "2026-09-02T00:00:00Z");
        flagged(flaggedUser);
        suspendedUser.setAccountStatus(AccountStatus.SUSPENDED);
        booked(1, 3, 0, "2026-12-09T00:00:00Z");
        booked(5, 1, 0, "2026-12-09T00:00:00Z");
        org.mockito.Mockito.when(bookingRepository.customerIdsWithBookingsBetween(any(), any()))
                .thenReturn(List.of(1L, 5L, 777L));   // 777 is not a customer any more

        AdminCustomerStatsResponse stats = service.stats("Asia/Kolkata", now);

        assertThat(stats.totalCustomers()).isEqualTo(6);
        assertThat(stats.newThisMonth()).isEqualTo(2);
        assertThat(stats.newPrevMonth()).isEqualTo(1);
        assertThat(stats.activeThisMonth()).isEqualTo(2);
        assertThat(stats.repeatClients()).isEqualTo(1);
        assertThat(stats.flaggedCount()).isEqualTo(1);
        assertThat(stats.suspendedCount()).isEqualTo(1);
        // The month window is the calendar month in India, not in UTC.
        verify(bookingRepository).customerIdsWithBookingsBetween(
                Instant.parse("2026-11-30T18:30:00Z"), Instant.parse("2026-12-31T18:30:00Z"));
    }

    @Test
    void anUnknownTimeZoneIsRejected() {
        assertThatThrownBy(() -> service.stats("Mars/Base")).isInstanceOf(IllegalArgumentException.class);
    }

    // --- detail and batch ---------------------------------------------------------------------

    @Test
    void aMissingCustomerOrOneWhoIsNotACustomerIsNotFound() {
        lenient().when(userRepository.findById(3L)).thenReturn(Optional.of(
                User.builder().id(3L).fullName("Pro").role(Role.PROFESSIONAL).build()));
        lenient().when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(3L)).isInstanceOf(ResourceNotFoundException.class).hasMessage("Customer not found: 3");
        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(ResourceNotFoundException.class).hasMessage("Customer not found: 99");
    }

    @Test
    void getManyKeepsRequestOrderAndDropsUnknownAndNonCustomerIds() {
        User first = customer(8, "Palak", "2026-10-01T00:00:00Z");
        User second = customer(9, "Rohan", "2026-10-02T00:00:00Z");
        User professional = User.builder().id(3L).fullName("Pro").role(Role.PROFESSIONAL).build();
        lenient().when(userRepository.findByIdIn(any())).thenReturn(List.of(first, professional, second));

        List<AdminCustomerResponse> result = service.getMany(List.of(9L, 3L, 8L, 99L, 8L));

        assertThat(result).extracting(AdminCustomerResponse::id).containsExactly(9L, 8L);
    }

    // --- note, flag, status ------------------------------------------------------------------------

    @Test
    void aNoteIsTrimmedStampedAndAnEmptyOneClearsIt() {
        User user = customer(1, "Palak Goyal", "2026-10-01T00:00:00Z");
        CustomerAdminProfile saved = CustomerAdminProfile.builder().user(user).build();
        lenient().when(adminProfileRepository.findByUserId(1L)).thenReturn(Optional.of(saved));

        service.setNote(1L, "  Prefers mornings  ");
        assertThat(saved.getNote()).isEqualTo("Prefers mornings");
        assertThat(saved.getNoteUpdatedAt()).isNotNull();

        service.setNote(1L, "   ");
        assertThat(saved.getNote()).isNull();
        assertThat(saved.getNoteUpdatedAt()).isNull();
    }

    @Test
    void flaggingStoresTheReasonAndUnflaggingClearsIt() {
        User user = customer(1, "Palak Goyal", "2026-10-01T00:00:00Z");
        CustomerAdminProfile saved = CustomerAdminProfile.builder().user(user).build();
        lenient().when(adminProfileRepository.findByUserId(1L)).thenReturn(Optional.of(saved));

        service.setFlag(1L, true, "  Chargebacks ");
        assertThat(saved.isFlagged()).isTrue();
        assertThat(saved.getFlagReason()).isEqualTo("Chargebacks");
        assertThat(saved.getFlaggedAt()).isNotNull();

        service.setFlag(1L, false, "ignored");
        assertThat(saved.isFlagged()).isFalse();
        assertThat(saved.getFlagReason()).isNull();
        assertThat(saved.getFlaggedAt()).isNull();
    }

    @Test
    void aFirstTimeNoteCreatesTheAdminProfile() {
        customer(1, "Palak Goyal", "2026-10-01T00:00:00Z");
        lenient().when(adminProfileRepository.findByUserId(1L)).thenReturn(Optional.empty());

        service.setNote(1L, "First note");

        verify(adminProfileRepository).save(any(CustomerAdminProfile.class));
    }

    @Test
    void suspendingNeedsAReasonEndsEverySessionAndRecordsWhy() {
        User user = customer(1, "Palak Goyal", "2026-10-01T00:00:00Z");
        CustomerAdminProfile saved = CustomerAdminProfile.builder().user(user).build();
        lenient().when(adminProfileRepository.findByUserId(1L)).thenReturn(Optional.of(saved));

        assertThatThrownBy(() -> service.setStatus(1L, AccountStatus.SUSPENDED, "  "))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("reason");
        verify(refreshTokenService, never()).revokeAllForUser(any());
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);

        AdminCustomerResponse response = service.setStatus(1L, AccountStatus.SUSPENDED, " Abusive to staff ");

        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.SUSPENDED);
        assertThat(saved.getSuspensionReason()).isEqualTo("Abusive to staff");
        assertThat(saved.getSuspendedAt()).isNotNull();
        assertThat(response.status()).isEqualTo(CustomerStatus.SUSPENDED);
        verify(refreshTokenService).revokeAllForUser(1L);
    }

    @Test
    void reinstatingClearsTheSuspensionAndTheSameStateIsAConflict() {
        User user = customer(1, "Palak Goyal", "2026-10-01T00:00:00Z");
        user.setAccountStatus(AccountStatus.SUSPENDED);
        CustomerAdminProfile saved = CustomerAdminProfile.builder().user(user)
                .suspensionReason("Abusive").suspendedAt(Instant.now()).build();
        lenient().when(adminProfileRepository.findByUserId(1L)).thenReturn(Optional.of(saved));

        assertThatThrownBy(() -> service.setStatus(1L, AccountStatus.SUSPENDED, "again"))
                .isInstanceOf(InvalidStateTransitionException.class);

        service.setStatus(1L, AccountStatus.ACTIVE, null);

        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(saved.getSuspensionReason()).isNull();
        assertThat(saved.getSuspendedAt()).isNull();
        verify(refreshTokenService, never()).revokeAllForUser(any());
    }
}
