package com.velora.backend.service.booking;

import com.velora.backend.dto.booking.AdminBookingFilter;
import com.velora.backend.dto.booking.BookingCountsResponse;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.booking.BookingMapper;
import com.velora.backend.repository.booking.BookingInspirationImageRepository;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.booking.BookingTimelineEventRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.review.ReviewRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceAdminTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BookingInspirationImageRepository inspirationImageRepository;
    @Mock private BookingTimelineEventRepository timelineEventRepository;
    @Mock private BookingMapper bookingMapper;
    @Mock private BookingEventRecorder eventRecorder;
    @Mock private QuotationRepository quotationRepository;
    @Mock private ReviewRepository reviewRepository;
    @InjectMocks private BookingService bookingService;

    private final User customer = User.builder().id(1L).fullName("Cust").role(Role.CUSTOMER).build();
    private final User oldPro = User.builder().id(2L).fullName("Old Pro").role(Role.PROFESSIONAL).build();
    private final User newPro = User.builder().id(3L).fullName("New Pro").role(Role.PROFESSIONAL).build();

    private Booking booking(BookingStatus status, User professional) {
        return Booking.builder().id(10L).customer(customer).professional(professional).status(status).build();
    }

    // --- reassign ---------------------------------------------------------------------------

    @Test
    void reassign_swapsTheProfessionalAndKeepsTheBookingPending() {
        Booking booking = booking(BookingStatus.PENDING, oldPro);
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking));
        when(userRepository.findById(3L)).thenReturn(Optional.of(newPro));
        when(bookingRepository.save(booking)).thenReturn(booking);

        bookingService.reassignProfessional(10L, 3L, "  declined by phone  ");

        assertThat(booking.getProfessional()).isSameAs(newPro);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING);
        verify(eventRecorder).recordReassigned(booking, oldPro, "declined by phone");
    }

    @Test
    void reassign_isRefusedOnceTheProfessionalHasAccepted() {
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking(BookingStatus.CONFIRMED, oldPro)));

        assertThatThrownBy(() -> bookingService.reassignProfessional(10L, 3L, null))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void reassign_isRefusedBeforeAnyoneIsAssigned_thatIsWhatAssignIsFor() {
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking(BookingStatus.PENDING_ASSIGNMENT, null)));

        assertThatThrownBy(() -> bookingService.reassignProfessional(10L, 3L, null))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void reassign_rejectsTheSameProfessionalAndNonProfessionals() {
        Booking booking = booking(BookingStatus.PENDING, oldPro);
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.reassignProfessional(10L, 2L, null))
                .isInstanceOf(IllegalArgumentException.class);

        when(userRepository.findById(1L)).thenReturn(Optional.of(customer));
        assertThatThrownBy(() -> bookingService.reassignProfessional(10L, 1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a professional");

        assertThat(booking.getProfessional()).isSameAs(oldPro);
    }

    @Test
    void reassign_unknownProfessionalIsNotFound() {
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking(BookingStatus.PENDING, oldPro)));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.reassignProfessional(10L, 99L, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void assignAndReassign_refuseAProfessionalWhoIsNotApproved() {
        for (ProfessionalApprovalStatus status : new ProfessionalApprovalStatus[] {
                ProfessionalApprovalStatus.PENDING, ProfessionalApprovalStatus.REJECTED,
                ProfessionalApprovalStatus.SUSPENDED}) {
            User unapproved = User.builder().id(3L).fullName("New Pro").role(Role.PROFESSIONAL).build();
            unapproved.setProfessionalProfile(ProfessionalProfile.builder().user(unapproved).approvalStatus(status).build());
            when(userRepository.findById(3L)).thenReturn(Optional.of(unapproved));

            Booking awaiting = booking(BookingStatus.PENDING_ASSIGNMENT, null);
            when(bookingRepository.findById(10L)).thenReturn(Optional.of(awaiting));
            assertThatThrownBy(() -> bookingService.assignProfessional(10L, 3L))
                    .isInstanceOf(InvalidStateTransitionException.class).hasMessageContaining("not been approved");

            Booking pending = booking(BookingStatus.PENDING, oldPro);
            when(bookingRepository.findById(10L)).thenReturn(Optional.of(pending));
            assertThatThrownBy(() -> bookingService.reassignProfessional(10L, 3L, null))
                    .isInstanceOf(InvalidStateTransitionException.class).hasMessageContaining("not been approved");

            assertThat(awaiting.getProfessional()).isNull();
            assertThat(pending.getProfessional()).isSameAs(oldPro);
        }
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void assign_acceptsAnApprovedProfessionalAndOneWithNoProfileRow() {
        User approved = User.builder().id(3L).fullName("Good Pro").role(Role.PROFESSIONAL).build();
        approved.setProfessionalProfile(ProfessionalProfile.builder().user(approved)
                .approvalStatus(ProfessionalApprovalStatus.APPROVED).build());
        when(userRepository.findById(3L)).thenReturn(Optional.of(approved));
        Booking awaiting = booking(BookingStatus.PENDING_ASSIGNMENT, null);
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(awaiting));
        when(bookingRepository.save(awaiting)).thenReturn(awaiting);

        bookingService.assignProfessional(10L, 3L);

        assertThat(awaiting.getProfessional()).isSameAs(approved);
    }

    // --- admin cancel -----------------------------------------------------------------------

    @Test
    void cancelAsAdmin_cancelsAnyOpenBookingAndNotifiesAsAnAdminCancellation() {
        Booking booking = booking(BookingStatus.CONFIRMED, oldPro);
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(booking)).thenReturn(booking);

        bookingService.cancelAsAdmin(10L, "Customer called to cancel");

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCancellationReason()).isEqualTo("Customer called to cancel");
        verify(eventRecorder).recordCancelledByAdmin(booking, BookingStatus.CONFIRMED);
        verify(eventRecorder, never()).recordCancelled(any(), any());
    }

    @Test
    void cancelAsAdmin_refusesAFinishedBooking() {
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking(BookingStatus.COMPLETED, oldPro)));

        assertThatThrownBy(() -> bookingService.cancelAsAdmin(10L, null))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void customerCancel_stillUsesTheCustomerNotification() {
        Booking booking = booking(BookingStatus.PENDING, oldPro);
        when(bookingRepository.findById(10L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(booking)).thenReturn(booking);

        bookingService.cancel(1L, 10L, null);

        verify(eventRecorder).recordCancelled(booking, BookingStatus.PENDING);
        verify(eventRecorder, never()).recordCancelledByAdmin(any(), any());
    }

    private static BookingRepository.StatusCount row(BookingStatus status, long total) {
        return new BookingRepository.StatusCount() {
            @Override public BookingStatus getStatus() { return status; }
            @Override public long getTotal() { return total; }
        };
    }

    // --- admin list and counts --------------------------------------------------------------

    @Test
    @SuppressWarnings("unchecked")
    void getBookingsForAdmin_queriesAcrossAllCustomersWithTheFilter() {
        PageRequest pageable = PageRequest.of(0, 20);
        when(bookingRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(Page.empty(pageable));

        PageResponse<?> result = bookingService.getBookingsForAdmin(
                new AdminBookingFilter(List.of(BookingStatus.PENDING), null, null, "Pune", true, null,
                        null, null, null, null, "rahul"),
                pageable);

        assertThat(result.content()).isEmpty();
        verify(bookingRepository).findAll(any(Specification.class), eq(pageable));
        verify(bookingRepository, never()).findByCustomerId(any(), any());
    }

    @Test
    void getCounts_forAnAdminAreTheWholePlatformsTotals() {
        // One grouped query; a status with no bookings is simply absent from it and must still read as 0.
        when(bookingRepository.countAllGroupedByStatus()).thenReturn(List.of(
                row(BookingStatus.PENDING_ASSIGNMENT, 1L), row(BookingStatus.COMPLETED, 5L)));
        when(quotationRepository.countByStatusAndBooking_StatusIn(eq(QuotationStatus.SENT), anyCollection()))
                .thenReturn(4L);

        BookingCountsResponse counts = bookingService.getCounts(99L, Role.ADMIN);

        assertThat(counts.byStatus().get(BookingStatus.PENDING_ASSIGNMENT)).isEqualTo(1L);
        assertThat(counts.byStatus().get(BookingStatus.COMPLETED)).isEqualTo(5L);
        assertThat(counts.byStatus().get(BookingStatus.CANCELLED)).isZero();
        assertThat(counts.awaitingQuotationResponse()).isEqualTo(4L);
        verify(bookingRepository, never()).countByCustomerGroupedByStatus(any());
        verify(bookingRepository, never()).countByProfessionalGroupedByStatus(any());
    }
}
