package com.velora.backend.service.quotation;

import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.quotation.QuotationMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.service.booking.BookingEventRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** "Viewed" means the customer opened it: nobody else's visit counts, and only the first one is recorded. */
@ExtendWith(MockitoExtension.class)
class QuotationViewedTrackingTest {

    @Mock private QuotationRepository quotationRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private BookingEventRecorder eventRecorder;

    private QuotationService service;
    private final User customer = User.builder().id(1L).fullName("Cust").role(Role.CUSTOMER).build();
    private final User professional = User.builder().id(2L).fullName("Pro").role(Role.PROFESSIONAL).build();
    private final Booking booking = Booking.builder().id(10L).customer(customer).professional(professional).build();

    @BeforeEach
    void setUp() {
        service = new QuotationService(quotationRepository, bookingRepository, new QuotationMapper(), eventRecorder, org.mockito.Mockito.mock(com.velora.backend.repository.quotation.QuotationEventRepository.class), org.mockito.Mockito.mock(com.velora.backend.repository.user.UserRepository.class), org.mockito.Mockito.mock(QuotationPdfService.class), org.mockito.Mockito.mock(com.velora.backend.service.commercial.CommercialSettingsService.class));
    }

    private Quotation quotation(QuotationStatus status) {
        Quotation quotation = Quotation.builder().id(70L).booking(booking).status(status)
                .totalAmount(new BigDecimal("2000")).build();
        when(quotationRepository.findByBookingId(10L)).thenReturn(Optional.of(quotation));
        return quotation;
    }

    @Test
    void theCustomersFirstOpenIsRecorded() {
        Quotation quotation = quotation(QuotationStatus.SENT);

        service.get(1L, 10L);

        assertThat(quotation.getViewedAt()).isNotNull();
        verify(quotationRepository).save(quotation);
    }

    @Test
    void laterOpensDoNotMoveTheTimestamp() {
        Quotation quotation = quotation(QuotationStatus.SENT);
        Instant first = Instant.parse("2026-12-01T10:00:00Z");
        quotation.setViewedAt(first);

        service.get(1L, 10L);

        assertThat(quotation.getViewedAt()).isEqualTo(first);
        verify(quotationRepository, never()).save(any());
    }

    @Test
    void theProfessionalOpeningItIsNotAView() {
        Quotation quotation = quotation(QuotationStatus.SENT);

        service.get(2L, 10L);

        assertThat(quotation.getViewedAt()).isNull();
        verify(quotationRepository, never()).save(any());
    }

    @Test
    void aDraftTheCustomerCannotSeeIsNeverMarkedViewed() {
        Quotation quotation = quotation(QuotationStatus.DRAFT);

        assertThatThrownBy(() -> service.get(1L, 10L)).isInstanceOf(ResourceNotFoundException.class);

        assertThat(quotation.getViewedAt()).isNull();
    }

    @Test
    void anOutsidersVisitIsRefusedAndNotRecorded() {
        Quotation quotation = quotation(QuotationStatus.SENT);

        assertThatThrownBy(() -> service.get(99L, 10L)).isInstanceOf(ResourceNotFoundException.class);

        assertThat(quotation.getViewedAt()).isNull();
    }
}
