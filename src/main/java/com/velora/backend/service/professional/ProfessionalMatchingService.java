package com.velora.backend.service.professional;

import com.velora.backend.dto.booking.ProfessionalMatchResponse;
import com.velora.backend.dto.booking.ScoreBreakdown;
import com.velora.backend.entity.professional.AvailabilityStatus;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.InteriorDesignDetails;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProfessionalMatchingService {

    private static final int MAX_RESULTS = 10;
    private static final Set<BookingStatus> ACTIVE_STATUSES = Set.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);
    private static final BigDecimal NEUTRAL_RATING = new BigDecimal("3.0");
    private static final BigDecimal BUDGET_FIT_RATIO = new BigDecimal("0.7");

    private final BookingRepository bookingRepository;
    private final ProfessionalProfileRepository professionalProfileRepository;
    private final PortfolioItemRepository portfolioItemRepository;

    @Transactional(readOnly = true)
    public List<ProfessionalMatchResponse> recommend(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));

        // PENDING is allowed too: that is the window in which the admin can still reassign.
        if (booking.getStatus() != BookingStatus.PENDING_ASSIGNMENT && booking.getStatus() != BookingStatus.PENDING) {
            throw new InvalidStateTransitionException("This booking is not awaiting professional assignment");
        }

        Long currentProfessionalId = booking.getProfessional() != null ? booking.getProfessional().getId() : null;
        List<ProfessionalProfile> candidates = professionalProfileRepository.findByAvailabilityStatusAndApprovalStatus(
                AvailabilityStatus.AVAILABLE, ProfessionalApprovalStatus.APPROVED);

        return candidates.stream()
                .filter(profile -> !profile.getUser().getId().equals(currentProfessionalId))
                .map(profile -> score(profile, booking))
                .sorted(Comparator.comparingInt(ProfessionalMatchResponse::score).reversed()
                        .thenComparingLong(ProfessionalMatchResponse::activeBookings))
                .limit(MAX_RESULTS)
                .toList();
    }

    private ProfessionalMatchResponse score(ProfessionalProfile profile, Booking booking) {
        Long professionalId = profile.getUser().getId();
        ScoreBreakdown breakdown = new ScoreBreakdown(
                specializationScore(profile, booking),
                portfolioScore(professionalId, booking),
                experienceScore(profile),
                locationScore(profile, booking),
                ratingScore(profile),
                budgetScore(professionalId, booking));
        int total = breakdown.specialization() + breakdown.portfolio() + breakdown.experience()
                + breakdown.location() + breakdown.rating() + breakdown.budgetFit();

        return new ProfessionalMatchResponse(
                professionalId,
                profile.getUser().getFullName(),
                profile.getSpecialization(),
                profile.getCity(),
                profile.getYearsExperience(),
                profile.getAverageRating(),
                profile.getRatingCount(),
                profile.getAvailabilityStatus(),
                total,
                breakdown,
                activeBookingCount(professionalId)
        );
    }

    private int specializationScore(ProfessionalProfile profile, Booking booking) {
        String specialization = profile.getSpecialization();
        if (specialization == null || specialization.isBlank()) {
            return 0;
        }
        String lowerSpecialization = specialization.toLowerCase();

        boolean matchesCategory = booking.getCategory() != null
                && (lowerSpecialization.contains(booking.getCategory().getName().toLowerCase())
                || lowerSpecialization.contains(booking.getCategory().getRoot().getName().toLowerCase()));
        boolean matchesStyle = booking.getPreferredStyle() != null && !booking.getPreferredStyle().isBlank()
                && lowerSpecialization.contains(booking.getPreferredStyle().toLowerCase());

        return (matchesCategory || matchesStyle) ? 30 : 0;
    }

    private int portfolioScore(Long professionalId, Booking booking) {
        int score = 0;
        if (booking.getCategory() != null
                && portfolioItemRepository.countByProfessionalIdAndStatusAndCategoryIdIn(professionalId, PortfolioStatus.ACTIVE, categoryFamilyIds(booking.getCategory())) > 0) {
            score += 10;
        }
        if (booking.getPreferredStyle() != null && !booking.getPreferredStyle().isBlank()
                && portfolioItemRepository.countByProfessionalIdAndStatusAndStyleTagsTagIgnoreCase(professionalId, PortfolioStatus.ACTIVE, booking.getPreferredStyle()) > 0) {
            score += 10;
        }
        return score;
    }

    /** Root category plus all its subcategories: work anywhere in the trade counts as evidence. */
    private List<Long> categoryFamilyIds(Category category) {
        Category root = category.getRoot();
        List<Long> ids = new ArrayList<>();
        ids.add(root.getId());
        root.getSubcategories().forEach(sub -> ids.add(sub.getId()));
        return ids;
    }

    private int experienceScore(ProfessionalProfile profile) {
        Integer years = profile.getYearsExperience();
        if (years == null) {
            return 0;
        }
        int cappedYears = Math.min(years, 10);
        return (int) Math.round(cappedYears / 10.0 * 15);
    }

    private int locationScore(ProfessionalProfile profile, Booking booking) {
        if (profile.getCity() == null || booking.getLocation() == null) {
            return 0;
        }
        return profile.getCity().equalsIgnoreCase(booking.getLocation()) ? 15 : 0;
    }

    private int ratingScore(ProfessionalProfile profile) {
        BigDecimal rating = profile.getAverageRating() != null ? profile.getAverageRating() : NEUTRAL_RATING;
        return rating.multiply(new BigDecimal("15"))
                .divide(new BigDecimal("5"), 0, RoundingMode.HALF_UP)
                .intValue();
    }

    private int budgetScore(Long professionalId, Booking booking) {
        BigDecimal budget = booking.getBudgetMax() != null ? booking.getBudgetMax() : booking.getBudgetMin();
        if (budget == null) {
            return 0;
        }
        List<PortfolioItem> items = portfolioItemRepository.findByProfessionalIdAndStatus(professionalId, PortfolioStatus.ACTIVE);
        List<BigDecimal> prices = items.stream()
                .map(PortfolioItem::getInteriorDesignDetails)
                .filter(details -> details != null)
                .map(InteriorDesignDetails::getPriceEstimate)
                .filter(price -> price != null)
                .toList();
        if (prices.isEmpty()) {
            return 0;
        }
        BigDecimal average = prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(new BigDecimal(prices.size()), 2, RoundingMode.HALF_UP);
        BigDecimal affordableThreshold = average.multiply(BUDGET_FIT_RATIO);
        return budget.compareTo(affordableThreshold) >= 0 ? 5 : 0;
    }

    private long activeBookingCount(Long professionalId) {
        return bookingRepository.countByProfessionalIdAndStatusIn(professionalId, ACTIVE_STATUSES);
    }
}
