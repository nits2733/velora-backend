package com.velora.backend.service.estimate;

import com.velora.backend.dto.estimate.EstimateItemRequest;
import com.velora.backend.dto.estimate.SaveEstimateInputRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.estimate.EstimateInput;
import com.velora.backend.entity.quotation.CostCategory;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.sitevisit.SiteVisit;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.estimate.EstimateInputMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.estimate.EstimateInputRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.sitevisit.SiteVisitRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.media.ImageUrlPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EstimateInputServiceTest {

    @Mock EstimateInputRepository repository;
    @Mock BookingRepository bookingRepository;
    @Mock SiteVisitRepository siteVisitRepository;
    @Mock QuotationRepository quotationRepository;
    @Mock UserRepository userRepository;
    @Mock ImageUrlPolicy imageUrlPolicy;

    private EstimateInputService service;
    private Booking booking;

    private static UserPrincipal staff(long id, Permission... p) {
        return new UserPrincipal(id, "s" + id + "@t.test", "h", Role.STAFF, false, null, Set.of(p));
    }

    private final UserPrincipal technical = staff(30, Permission.PROVIDE_ESTIMATE_INPUT);
    private final UserPrincipal supervisor = staff(31, Permission.SUPERVISE_PROJECTS);
    private final UserPrincipal preparer = staff(10, Permission.PREPARE_QUOTATIONS);
    private final UserPrincipal nobody = staff(40, Permission.MANAGE_CUSTOMERS);

    private SaveEstimateInputRequest body(String amount) {
        return new SaveEstimateInputRequest(null, "notes",
                List.of(new EstimateItemRequest(CostCategory.MATERIAL, "Paint", null, null, null, new BigDecimal(amount))));
    }

    @BeforeEach
    void setUp() {
        service = new EstimateInputService(repository, bookingRepository, siteVisitRepository, quotationRepository,
                userRepository, new EstimateInputMapper(), imageUrlPolicy);
        booking = Booking.builder().id(5L).customer(User.builder().id(1L).role(Role.CUSTOMER).fullName("C").build())
                .status(BookingStatus.PENDING_ASSIGNMENT).build();
        lenient().when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        lenient().when(userRepository.getReferenceById(any())).thenAnswer(i -> User.builder().id(i.getArgument(0)).fullName("u").build());
        lenient().when(repository.save(any(EstimateInput.class))).thenAnswer(i -> {
            EstimateInput e = i.getArgument(0);
            if (e.getId() == null) e.setId(1L);
            return e;
        });
    }

    @Test
    void aTechnicalProviderMayCreate() {
        assertThat(service.create(technical, 5L, body("100")).technicalNotes()).isEqualTo("notes");
        verify(repository).save(any());
    }

    @Test
    void staffWithoutTheDutyOrWithOnlyQuotationDutiesMayNot() {
        assertThatThrownBy(() -> service.create(nobody, 5L, body("1"))).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.create(preparer, 5L, body("1"))).isInstanceOf(UnauthorizedActionException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void aSupervisorMayOnlyWhenTheyAreTheAssignedVisitor() {
        assertThatThrownBy(() -> service.create(supervisor, 5L, body("1"))).isInstanceOf(UnauthorizedActionException.class);
        SiteVisit visit = SiteVisit.builder().booking(booking).visitor(User.builder().id(31L).build()).build();
        when(siteVisitRepository.findByBookingIdOrderByScheduledAtDesc(5L)).thenReturn(List.of(visit));
        assertThat(service.create(supervisor, 5L, body("1"))).isNotNull();
    }

    @Test
    void aLineWhoseAmountIsNotQuantityTimesUnitCostIsRefused() {
        var bad = new SaveEstimateInputRequest(null, null, List.of(new EstimateItemRequest(CostCategory.LABOUR, "Crew",
                new BigDecimal("3"), "day", new BigDecimal("100"), new BigDecimal("250"))));
        assertThatThrownBy(() -> service.create(technical, 5L, bad)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyTheAuthorChangesAnInputAndNotOnceTheQuotationIsAccepted() {
        EstimateInput own = EstimateInput.builder().id(9L).booking(booking).submittedBy(User.builder().id(30L).build()).build();
        when(repository.findWithDetailsById(9L)).thenReturn(Optional.of(own));
        UserPrincipal otherTechnical = staff(32, Permission.PROVIDE_ESTIMATE_INPUT);
        assertThatThrownBy(() -> service.update(otherTechnical, 9L, body("1"))).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.delete(otherTechnical, 9L)).isInstanceOf(UnauthorizedActionException.class);

        Quotation accepted = Quotation.builder().id(2L).booking(booking).status(QuotationStatus.ACCEPTED).build();
        when(quotationRepository.findByBookingId(5L)).thenReturn(Optional.of(accepted));
        assertThatThrownBy(() -> service.update(technical, 9L, body("1"))).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void listShowsAProviderOnlyTheirOwnAndAPreparerEverything() {
        EstimateInput mine = EstimateInput.builder().id(1L).booking(booking).submittedBy(User.builder().id(30L).fullName("a").build()).build();
        EstimateInput theirs = EstimateInput.builder().id(2L).booking(booking).submittedBy(User.builder().id(32L).fullName("b").build()).build();
        when(repository.findByBookingIdOrderByCreatedAtAsc(5L)).thenReturn(List.of(mine, theirs));
        assertThat(service.list(technical, 5L)).hasSize(1);
        assertThat(service.list(preparer, 5L)).hasSize(2);
        assertThatThrownBy(() -> service.list(nobody, 5L)).isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void aClosedRequestRefusesNewInputs() {
        booking.setStatus(BookingStatus.CANCELLED);
        assertThatThrownBy(() -> service.create(technical, 5L, body("1"))).isInstanceOf(InvalidStateTransitionException.class);
    }
}
