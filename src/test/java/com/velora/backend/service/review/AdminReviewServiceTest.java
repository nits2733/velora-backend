package com.velora.backend.service.review;

import com.velora.backend.dto.review.AdminReviewFilter;
import com.velora.backend.dto.review.AdminReviewSummaryResponse;
import com.velora.backend.repository.review.ReviewRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminReviewServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    @Mock private ReviewRepository reviewRepository;
    @InjectMocks private AdminReviewService service;

    @Test
    void averageIsExactAndNullWithoutReviews() {
        assertThat(AdminReviewService.average(Map.of())).isNull();
        assertThat(AdminReviewService.average(Map.of(5, 2L, 4, 1L))).isEqualByComparingTo("4.67");
    }

    @Test
    void summaryBuildsDistributionLowCountAndPositiveShare() {
        // all-time window (from == null) call, then last-30-days, this month, previous month
        when(reviewRepository.countByRating(any(), any())).thenReturn(Map.of(5, 6L, 4, 2L, 3, 1L, 1, 1L));

        AdminReviewSummaryResponse r = service.summary(null, null, null, NOW);

        assertThat(r.total()).isEqualTo(10);
        assertThat(r.distribution()).extracting(AdminReviewSummaryResponse.StarCount::rating)
                .containsExactly(5, 4, 3, 2, 1);
        assertThat(r.distribution()).extracting(AdminReviewSummaryResponse.StarCount::count)
                .containsExactly(6L, 2L, 1L, 0L, 1L);
        assertThat(r.lowRatingCount()).isEqualTo(2);
        assertThat(r.average()).isEqualByComparingTo("4.20");
        assertThat(r.positive().days()).isEqualTo(30);
        assertThat(r.positive().percent()).isEqualByComparingTo("80.0");
    }

    @Test
    void monthOverMonthChangeIsOmittedWhenEitherMonthIsEmpty() {
        when(reviewRepository.countByRating(any(), any())).thenReturn(Map.of(4, 1L));
        // previous month = [Nov 1, Dec 1) is the only call with a non-null upper bound that is also non-null start
        when(reviewRepository.countByRating(Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z")))
                .thenReturn(Map.of());

        AdminReviewSummaryResponse r = service.summary(null, null, null, NOW);

        assertThat(r.monthOverMonth().thisMonthAverage()).isEqualByComparingTo("4.00");
        assertThat(r.monthOverMonth().previousMonthAverage()).isNull();
        assertThat(r.monthOverMonth().change()).isNull();
    }

    @Test
    void monthOverMonthChangeIsThisMinusPrevious() {
        when(reviewRepository.countByRating(Instant.parse("2026-12-01T00:00:00Z"), null)).thenReturn(Map.of(5, 1L));
        when(reviewRepository.countByRating(Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z")))
                .thenReturn(Map.of(4, 1L));
        when(reviewRepository.countByRating(isNull(), isNull())).thenReturn(Map.of());
        when(reviewRepository.countByRating(Instant.parse("2026-11-10T10:00:00Z"), null)).thenReturn(Map.of());

        AdminReviewSummaryResponse r = service.summary(null, null, null, NOW);

        assertThat(r.monthOverMonth().change()).isEqualByComparingTo(new BigDecimal("1.00"));
        assertThat(r.total()).isZero();
        assertThat(r.average()).isNull();
        assertThat(r.positive().percent()).isNull();
    }

    @Test
    void summaryWindowUsesTheZoneAndInclusiveEnd() {
        when(reviewRepository.countByRating(any(), any())).thenReturn(Map.of());
        service.summary(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"), "Asia/Kolkata", NOW);
        org.mockito.Mockito.verify(reviewRepository).countByRating(
                Instant.parse("2026-11-30T18:30:00Z"), Instant.parse("2026-12-31T18:30:00Z"));
    }

    @Test
    void badInputIsRejected() {
        assertThatThrownBy(() -> service.summary(LocalDate.parse("2026-12-01"), null, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.summary(LocalDate.parse("2026-12-05"), LocalDate.parse("2026-12-01"), null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.summary(null, null, "Mars/Base", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(filter(6, null), 0, 20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(filter(null, 0), 0, 20)).isInstanceOf(IllegalArgumentException.class);
    }

    private static AdminReviewFilter filter(Integer rating, Integer max) {
        return new AdminReviewFilter(rating, max, null, null, null, null, null, null, "createdAt", false);
    }
}
