package com.velora.backend.service;

import com.velora.backend.dto.quotation.QuotationResponse;
import com.velora.backend.dto.review.ReviewResponse;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.review.Review;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.quotation.QuotationMapper;
import com.velora.backend.mapper.review.ReviewMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.review.ReviewRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.booking.BookingEventRecorder;
import com.velora.backend.service.quotation.QuotationService;
import com.velora.backend.service.review.ReviewService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** What the admin's request-detail page reads: a booking's quotation and its review. */
@ExtendWith(MockitoExtension.class)
class AdminReadAccessServicesTest {

    @Mock private QuotationRepository quotationRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private BookingEventRecorder eventRecorder;
    @Mock private ReviewRepository reviewRepository;
    @Mock private ProfessionalProfileRepository professionalProfileRepository;
    @Mock private UserRepository userRepository;

    private final User customer = User.builder().id(1L).fullName("Cust").role(Role.CUSTOMER).build();
    private final User professional = User.builder().id(2L).fullName("Pro").role(Role.PROFESSIONAL).build();
    private final Booking booking = Booking.builder().id(10L).customer(customer).professional(professional).build();

    private QuotationService quotationService() {
        return new QuotationService(quotationRepository, bookingRepository, new QuotationMapper(), eventRecorder, org.mockito.Mockito.mock(com.velora.backend.repository.quotation.QuotationEventRepository.class), org.mockito.Mockito.mock(com.velora.backend.repository.user.UserRepository.class), org.mockito.Mockito.mock(com.velora.backend.service.quotation.QuotationPdfService.class), org.mockito.Mockito.mock(com.velora.backend.service.commercial.CommercialSettingsService.class));
    }

    private ReviewService reviewService() {
        return new ReviewService(reviewRepository, bookingRepository, professionalProfileRepository,
                userRepository, new ReviewMapper());
    }

    @Test
    void anAdminReadsAnyQuotationEvenThoughTheyAreNotAParticipant() {
        when(quotationRepository.findByBookingId(10L)).thenReturn(Optional.of(Quotation.builder()
                .id(70L).booking(booking).status(QuotationStatus.SENT).totalAmount(new BigDecimal("2000")).build()));

        QuotationResponse response = quotationService().getAsAdmin(10L);

        assertThat(response.status()).isEqualTo(QuotationStatus.SENT);
        assertThat(response.totalAmount()).isEqualByComparingTo("2000");
    }

    @Test
    void anAdminAlsoSeesADraftThatTheCustomerCannot() {
        when(quotationRepository.findByBookingId(10L)).thenReturn(Optional.of(Quotation.builder()
                .id(70L).booking(booking).status(QuotationStatus.DRAFT).build()));

        assertThat(quotationService().getAsAdmin(10L).status()).isEqualTo(QuotationStatus.DRAFT);
        assertThatThrownBy(() -> quotationService().get(1L, 10L)).isInstanceOf(ResourceNotFoundException.class);
        // A user who is not a participant still gets nothing through the ordinary path.
        assertThatThrownBy(() -> quotationService().get(99L, 10L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aBookingWithNoQuotationIsNotFoundForAnAdminToo() {
        when(quotationRepository.findByBookingId(11L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> quotationService().getAsAdmin(11L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void theReviewOfABookingIsReturnedToTheAdmin() {
        when(reviewRepository.findByBookingId(10L)).thenReturn(Optional.of(Review.builder()
                .id(5L).booking(booking).customer(customer).professional(professional)
                .rating(4).comment("Neat work").createdAt(Instant.parse("2026-12-01T10:00:00Z")).build()));

        ReviewResponse review = reviewService().getForBooking(10L);

        assertThat(review.bookingId()).isEqualTo(10L);
        assertThat(review.rating()).isEqualTo(4);
        assertThat(review.comment()).isEqualTo("Neat work");
    }

    @Test
    void aBookingWithNoReviewYetIsNotFound() {
        when(reviewRepository.findByBookingId(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reviewService().getForBooking(10L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("10");
    }
}
