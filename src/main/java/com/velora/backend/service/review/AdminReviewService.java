package com.velora.backend.service.review;

import com.velora.backend.dto.review.AdminReviewFilter;
import com.velora.backend.dto.review.AdminReviewResponse;
import com.velora.backend.dto.review.AdminReviewSummaryResponse;
import com.velora.backend.dto.review.AdminReviewSummaryResponse.MonthOverMonth;
import com.velora.backend.dto.review.AdminReviewSummaryResponse.Positive;
import com.velora.backend.dto.review.AdminReviewSummaryResponse.StarCount;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.review.Review;
import com.velora.backend.repository.review.ReviewRepository;
import com.velora.backend.repository.review.ReviewSpecifications;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Every review across the platform, for the admin Reviews page. Read-only. */
@Service
@RequiredArgsConstructor
public class AdminReviewService {

    static final int POSITIVE_WINDOW_DAYS = 30;
    private static final int LOW_RATING_MAX = 3;

    private final ReviewRepository reviewRepository;

    @Transactional(readOnly = true)
    public PageResponse<AdminReviewResponse> list(AdminReviewFilter filter, int page, int size) {
        requireStars(filter.rating(), "rating");
        requireStars(filter.maxRating(), "maxRating");
        if (filter.from() != null && filter.to() != null && filter.to().isBefore(filter.from())) {
            throw new IllegalArgumentException("'to' must not be before 'from'");
        }
        ZoneId zone = parseZone(filter.zone());
        Instant from = filter.from() == null ? null : filter.from().atStartOfDay(zone).toInstant();
        Instant before = filter.to() == null ? null : filter.to().plusDays(1).atStartOfDay(zone).toInstant();

        Specification<Review> spec = Specification
                .where(ReviewSpecifications.hasRating(filter.rating()))
                .and(ReviewSpecifications.ratingAtMost(filter.maxRating()))
                .and(ReviewSpecifications.byProfessional(filter.professionalId()))
                .and(ReviewSpecifications.byCustomer(filter.customerId()))
                .and(ReviewSpecifications.createdBetween(from, before))
                .and(ReviewSpecifications.matchesSearch(filter.search()));

        Sort.Direction direction = filter.ascending() ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = "rating".equals(filter.sortBy())
                ? Sort.by(direction, "rating").and(Sort.by(Sort.Direction.DESC, "createdAt"))
                : Sort.by(direction, "createdAt");
        sort = sort.and(Sort.by(direction, "id"));      // id breaks ties so paging never repeats or skips a row

        Page<Review> reviews = reviewRepository.findAll(spec, PageRequest.of(page, size, sort));
        return PageResponse.from(reviews.map(AdminReviewService::toRow));
    }

    @Transactional(readOnly = true)
    public AdminReviewSummaryResponse summary(LocalDate from, LocalDate to, String zone) {
        return summary(from, to, zone, Instant.now());
    }

    AdminReviewSummaryResponse summary(LocalDate from, LocalDate to, String zone, Instant now) {
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException("Give both 'from' and 'to', or neither");
        }
        if (from != null && to.isBefore(from)) {
            throw new IllegalArgumentException("'to' must not be before 'from'");
        }
        ZoneId zoneId = parseZone(zone);
        Instant start = from == null ? null : from.atStartOfDay(zoneId).toInstant();
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay(zoneId).toInstant();

        Map<Integer, Long> window = reviewRepository.countByRating(start, end);
        long total = window.values().stream().mapToLong(Long::longValue).sum();
        List<StarCount> distribution = new ArrayList<>();
        for (int stars = 5; stars >= 1; stars--) {
            distribution.add(new StarCount(stars, window.getOrDefault(stars, 0L)));
        }
        long low = 0;
        for (int stars = 1; stars <= LOW_RATING_MAX; stars++) {
            low += window.getOrDefault(stars, 0L);
        }

        Map<Integer, Long> recent = reviewRepository.countByRating(now.minus(java.time.Duration.ofDays(POSITIVE_WINDOW_DAYS)), null);
        long recentTotal = recent.values().stream().mapToLong(Long::longValue).sum();
        long positive = recent.getOrDefault(4, 0L) + recent.getOrDefault(5, 0L);
        BigDecimal positivePercent = recentTotal == 0 ? null
                : BigDecimal.valueOf(positive * 100.0 / recentTotal).setScale(1, RoundingMode.HALF_UP);

        ZonedDateTime local = now.atZone(zoneId);
        Instant thisMonth = local.toLocalDate().withDayOfMonth(1).atStartOfDay(zoneId).toInstant();
        Instant previousMonth = local.toLocalDate().withDayOfMonth(1).minusMonths(1).atStartOfDay(zoneId).toInstant();
        Map<Integer, Long> thisCounts = reviewRepository.countByRating(thisMonth, null);
        Map<Integer, Long> previousCounts = reviewRepository.countByRating(previousMonth, thisMonth);
        BigDecimal thisAvg = average(thisCounts);
        BigDecimal previousAvg = average(previousCounts);
        BigDecimal change = thisAvg == null || previousAvg == null ? null : thisAvg.subtract(previousAvg);

        return new AdminReviewSummaryResponse(from, to, total, average(window), distribution, low,
                new Positive(POSITIVE_WINDOW_DAYS, positive, recentTotal, positivePercent),
                new MonthOverMonth(thisAvg, count(thisCounts), previousAvg, count(previousCounts), change));
    }

    /** Mean star rating from a distribution (exact: sum of stars x reviews over reviews), or null with no reviews. */
    static BigDecimal average(Map<Integer, Long> counts) {
        long total = count(counts);
        if (total == 0) {
            return null;
        }
        long stars = counts.entrySet().stream().mapToLong(e -> e.getKey() * e.getValue()).sum();
        return BigDecimal.valueOf(stars).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }

    private static long count(Map<Integer, Long> counts) {
        return counts.values().stream().mapToLong(Long::longValue).sum();
    }

    private static AdminReviewResponse toRow(Review review) {
        ProfessionalProfile profile = review.getProfessional().getProfessionalProfile();
        return new AdminReviewResponse(review.getId(), review.getRating(), review.getComment(), review.getCreatedAt(),
                review.getBooking().getId(), "GRV-" + review.getBooking().getId(),
                review.getProfessional().getId(), review.getProfessional().getFullName(),
                profile == null ? null : profile.getSpecialization(),
                review.getCustomer().getId(), review.getCustomer().getFullName());
    }

    private static void requireStars(Integer value, String name) {
        if (value != null && (value < 1 || value > 5)) {
            throw new IllegalArgumentException(name + " must be between 1 and 5");
        }
    }

    private static ZoneId parseZone(String zone) {
        try {
            return zone == null || zone.isBlank() ? ZoneId.of("UTC") : ZoneId.of(zone.trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + zone);
        }
    }
}
