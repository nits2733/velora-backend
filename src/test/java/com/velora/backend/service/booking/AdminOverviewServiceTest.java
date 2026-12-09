package com.velora.backend.service.booking;

import com.velora.backend.dto.booking.AdminActivityResponse;
import com.velora.backend.dto.booking.AdminSummaryResponse;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.BookingTimelineEvent;
import com.velora.backend.entity.booking.TimelineEventType;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminOverviewServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");

    @Mock private BookingTimelineEventRepository timelineEventRepository;
    @Mock private ProfessionalProfileRepository professionalProfileRepository;
    @InjectMocks private AdminOverviewService service;

    private static BookingTimelineEvent event(long bookingId, TimelineEventType type, String at) {
        return BookingTimelineEvent.builder()
                .id(bookingId * 100 + type.ordinal())
                .booking(Booking.builder().id(bookingId).build())
                .eventType(type)
                .toStatus(BookingStatus.PENDING)
                .note(type.name())
                .createdAt(Instant.parse(at))
                .build();
    }

    private static ProfessionalProfile rated(String average, int count) {
        return ProfessionalProfile.builder().averageRating(new BigDecimal(average)).ratingCount(count).build();
    }

    @Test
    void timeToAssignIsTheAverageGapBetweenSubmissionAndTheFirstAssignment() {
        // Booking 1: 60 minutes. Booking 2: 120 minutes, and a later reassignment that must not count.
        when(timelineEventRepository.findByEventTypeAndCreatedAtGreaterThanEqual(eq(TimelineEventType.ASSIGNED), any()))
                .thenReturn(List.of(
                        event(1, TimelineEventType.ASSIGNED, "2026-12-08T11:00:00Z"),
                        event(2, TimelineEventType.ASSIGNED, "2026-12-08T12:00:00Z"),
                        event(2, TimelineEventType.ASSIGNED, "2026-12-09T09:00:00Z")));
        when(timelineEventRepository.findByBookingIdInAndEventType(any(Collection.class), eq(TimelineEventType.SUBMITTED)))
                .thenReturn(List.of(
                        event(1, TimelineEventType.SUBMITTED, "2026-12-08T10:00:00Z"),
                        event(2, TimelineEventType.SUBMITTED, "2026-12-08T10:00:00Z")));

        AdminSummaryResponse summary = service.summary(NOW);

        assertThat(summary.avgTimeToAssignMinutes()).isEqualTo(90L);
        assertThat(summary.assignedSampleSize()).isEqualTo(2);
        assertThat(summary.windowDays()).isEqualTo(30);
    }

    @Test
    void theWindowIsTheLastThirtyDays() {
        service.summary(NOW);

        verify(timelineEventRepository).findByEventTypeAndCreatedAtGreaterThanEqual(
                TimelineEventType.ASSIGNED, Instant.parse("2026-11-09T12:00:00Z"));
    }

    @Test
    void bookingsWithNoSubmittedEventAreLeftOutAndNoDataMeansNull() {
        when(timelineEventRepository.findByEventTypeAndCreatedAtGreaterThanEqual(eq(TimelineEventType.ASSIGNED), any()))
                .thenReturn(List.of(event(1, TimelineEventType.ASSIGNED, "2026-12-08T11:00:00Z")));
        when(timelineEventRepository.findByBookingIdInAndEventType(any(Collection.class), eq(TimelineEventType.SUBMITTED)))
                .thenReturn(List.of());

        AdminSummaryResponse summary = service.summary(NOW);

        assertThat(summary.avgTimeToAssignMinutes()).isNull();
        assertThat(summary.assignedSampleSize()).isZero();
        assertThat(summary.avgRating()).isNull();
        assertThat(summary.ratingCount()).isZero();
    }

    @Test
    void averageRatingIsWeightedByHowManyReviewsEachProfessionalHas() {
        // (5.0 x 1 + 3.0 x 3) / 4 = 3.50, not the plain mean of the two averages (4.00).
        when(professionalProfileRepository.findByRatingCountGreaterThan(0))
                .thenReturn(List.of(rated("5.00", 1), rated("3.00", 3)));

        AdminSummaryResponse summary = service.summary(NOW);

        assertThat(summary.avgRating()).isEqualByComparingTo("3.50");
        assertThat(summary.ratingCount()).isEqualTo(4);
    }

    @Test
    void activityIsMappedNewestFirstAndTheLimitIsClamped() {
        when(timelineEventRepository.findAllByOrderByCreatedAtDescIdDesc(any(Pageable.class)))
                .thenReturn(List.of(event(3, TimelineEventType.ASSIGNED, "2026-12-09T10:00:00Z")));

        List<AdminActivityResponse> feed = service.recentActivity(500);

        assertThat(feed).singleElement().satisfies(item -> {
            assertThat(item.bookingId()).isEqualTo(3L);
            assertThat(item.eventType()).isEqualTo(TimelineEventType.ASSIGNED);
            assertThat(item.toStatus()).isEqualTo(BookingStatus.PENDING);
        });
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(timelineEventRepository).findAllByOrderByCreatedAtDescIdDesc(pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(AdminOverviewService.MAX_ACTIVITY);

        service.recentActivity(0);
        verify(timelineEventRepository, org.mockito.Mockito.times(2))
                .findAllByOrderByCreatedAtDescIdDesc(pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(1);
    }
}
