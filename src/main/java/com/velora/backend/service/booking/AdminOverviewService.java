package com.velora.backend.service.booking;

import com.velora.backend.dto.booking.AdminActivityResponse;
import com.velora.backend.dto.booking.AdminSummaryResponse;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The admin dashboard's headline numbers and activity feed. */
@Service
@RequiredArgsConstructor
public class AdminOverviewService {

    static final int WINDOW_DAYS = 30;
    static final int MAX_ACTIVITY = 50;

    private final BookingTimelineEventRepository timelineEventRepository;
    private final ProfessionalProfileRepository professionalProfileRepository;

    @Transactional(readOnly = true)
    public AdminSummaryResponse summary() {
        return summary(Instant.now());
    }

    AdminSummaryResponse summary(Instant now) {
        Long avgMinutes = null;
        long sample = 0;

        // A booking's FIRST "assigned" event is its assignment; later ones are reassignments, which say
        // nothing about how quickly Velora first picked someone.
        Map<Long, Instant> firstAssigned = new HashMap<>();
        timelineEventRepository.findByEventTypeAndCreatedAtGreaterThanEqual(
                        TimelineEventType.ASSIGNED, now.minus(Duration.ofDays(WINDOW_DAYS)))
                .forEach(event -> firstAssigned.merge(event.getBooking().getId(), event.getCreatedAt(),
                        (a, b) -> a.isBefore(b) ? a : b));

        if (!firstAssigned.isEmpty()) {
            long totalMinutes = 0;
            for (BookingTimelineEvent submitted : timelineEventRepository
                    .findByBookingIdInAndEventType(firstAssigned.keySet(), TimelineEventType.SUBMITTED)) {
                Instant assignedAt = firstAssigned.get(submitted.getBooking().getId());
                // Bookings from before the timeline existed have no SUBMITTED row and are simply left out.
                if (assignedAt != null && !assignedAt.isBefore(submitted.getCreatedAt())) {
                    totalMinutes += Duration.between(submitted.getCreatedAt(), assignedAt).toMinutes();
                    sample++;
                }
            }
            if (sample > 0) {
                avgMinutes = Math.round((double) totalMinutes / sample);
            }
        }

        BigDecimal weighted = BigDecimal.ZERO;
        long ratings = 0;
        for (ProfessionalProfile profile : professionalProfileRepository.findByRatingCountGreaterThan(0)) {
            if (profile.getAverageRating() != null) {
                weighted = weighted.add(profile.getAverageRating().multiply(BigDecimal.valueOf(profile.getRatingCount())));
                ratings += profile.getRatingCount();
            }
        }
        BigDecimal avgRating = ratings == 0 ? null : weighted.divide(BigDecimal.valueOf(ratings), 2, RoundingMode.HALF_UP);

        return new AdminSummaryResponse(avgMinutes, sample, WINDOW_DAYS, avgRating, ratings);
    }

    @Transactional(readOnly = true)
    public List<AdminActivityResponse> recentActivity(int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), MAX_ACTIVITY);
        return timelineEventRepository.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, safeLimit)).stream()
                .map(event -> new AdminActivityResponse(
                        event.getId(),
                        event.getBooking().getId(),
                        event.getEventType(),
                        event.getFromStatus(),
                        event.getToStatus(),
                        event.getNote(),
                        event.getCreatedAt()))
                .toList();
    }
}
