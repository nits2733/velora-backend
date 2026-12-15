package com.velora.backend.service.booking;

import com.velora.backend.dto.booking.BookingRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.booking.BookingMapper;
import com.velora.backend.repository.booking.BookingInspirationImageRepository;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.review.ReviewRepository;
import com.velora.backend.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A customer can say which design they liked when they make a request; hidden services cannot be requested. */
@ExtendWith(MockitoExtension.class)
class BookingDesignReferenceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BookingInspirationImageRepository inspirationImageRepository;
    @Mock private BookingTimelineEventRepository timelineEventRepository;
    @Mock private BookingMapper bookingMapper;
    @Mock private BookingEventRecorder eventRecorder;
    @Mock private QuotationRepository quotationRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private PortfolioItemRepository portfolioItemRepository;

    private BookingService service;
    private final User customer = User.builder().id(1L).fullName("Cust").role(Role.CUSTOMER).build();
    private final Category room = Category.builder().id(3L).name("Kitchen").serviceGroup(ServiceGroup.HOME_PROJECT).build();

    @BeforeEach
    void setUp() {
        service = new BookingService(org.mockito.Mockito.mock(com.velora.backend.service.media.ImageUrlPolicy.class), bookingRepository, userRepository, categoryRepository, inspirationImageRepository,
                timelineEventRepository, org.mockito.Mockito.mock(com.velora.backend.repository.booking.BookingAssignmentDeclineRepository.class),
                bookingMapper, eventRecorder, quotationRepository, reviewRepository,
                portfolioItemRepository);
        lenient().when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        lenient().when(categoryRepository.findById(3L)).thenReturn(Optional.of(room));
        lenient().when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private BookingRequest request(Long categoryId, Long designId) {
        return new BookingRequest(RequestType.FULL_HOME_PROJECT, Instant.now().plusSeconds(86400), "notes", categoryId,
                null, null, null, null, "Pune", null, null, designId);
    }

    private PortfolioItem design(PortfolioStatus status) {
        return PortfolioItem.builder().id(9L).title("Warm Kitchen").category(room).status(status).build();
    }

    private Booking savedBooking() {
        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void aRequestCanPointAtAnActiveDesign() {
        PortfolioItem design = design(PortfolioStatus.ACTIVE);
        when(portfolioItemRepository.findById(9L)).thenReturn(Optional.of(design));

        service.createBooking(1L, request(3L, 9L));

        assertThat(savedBooking().getPortfolioItem()).isSameAs(design);
    }

    @Test
    void aRequestWithNoDesignHasNone() {
        service.createBooking(1L, request(3L, null));

        assertThat(savedBooking().getPortfolioItem()).isNull();
    }

    @Test
    void aDraftOrUnknownDesignIsRefusedAndNothingIsSaved() {
        when(portfolioItemRepository.findById(9L)).thenReturn(Optional.of(design(PortfolioStatus.DRAFT)));
        when(portfolioItemRepository.findById(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createBooking(1L, request(3L, 9L)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Design not found: 9");
        assertThatThrownBy(() -> service.createBooking(1L, request(3L, 10L)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Design not found: 10");

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void aHiddenServiceCannotBeRequested() {
        Category hidden = Category.builder().id(4L).name("Hidden").serviceGroup(ServiceGroup.HOME_PROJECT).active(false).build();
        Category underHidden = Category.builder().id(5L).name("Child").serviceGroup(ServiceGroup.HOME_PROJECT).parent(hidden).build();
        when(categoryRepository.findById(4L)).thenReturn(Optional.of(hidden));
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(underHidden));

        assertThatThrownBy(() -> service.createBooking(1L, request(4L, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not available");
        assertThatThrownBy(() -> service.createBooking(1L, request(5L, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not available");

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void theOldRequestShapeStillWorks() {
        BookingRequest old = new BookingRequest(RequestType.FULL_HOME_PROJECT, Instant.now().plusSeconds(86400), null,
                null, null, null, null, null, null, null, null);

        assertThat(old.portfolioItemId()).isNull();
        service.createBooking(1L, old);

        assertThat(savedBooking().getPortfolioItem()).isNull();
    }
}
