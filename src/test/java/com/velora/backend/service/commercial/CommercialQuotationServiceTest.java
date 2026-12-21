package com.velora.backend.service.commercial;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.velora.backend.dto.quotation.CommercialQuotationResponse;
import com.velora.backend.dto.quotation.CostLineRequest;
import com.velora.backend.dto.quotation.QuotationLineItemRequest;
import com.velora.backend.dto.quotation.SaveCommercialQuotationRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.commercial.CommercialSettings;
import com.velora.backend.entity.quotation.ApprovalStatus;
import com.velora.backend.entity.quotation.CostCategory;
import com.velora.backend.entity.quotation.LineKind;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.commercial.CommercialQuotationMapper;
import com.velora.backend.mapper.estimate.EstimateInputMapper;
import com.velora.backend.mapper.sitevisit.SiteVisitMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.estimate.EstimateInputRepository;
import com.velora.backend.repository.quotation.QuotationEventRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.quotation.QuotationRevisionRepository;
import com.velora.backend.repository.sitevisit.SiteVisitRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.booking.BookingEventRecorder;
import com.velora.backend.service.notification.NotificationService;
import com.velora.backend.service.quotation.QuotationPdfService;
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
class CommercialQuotationServiceTest {

    @Mock QuotationRepository quotationRepository;
    @Mock BookingRepository bookingRepository;
    @Mock UserRepository userRepository;
    @Mock SiteVisitRepository siteVisitRepository;
    @Mock EstimateInputRepository estimateInputRepository;
    @Mock QuotationEventRepository eventRepository;
    @Mock QuotationRevisionRepository revisionRepository;
    @Mock CommercialSettingsService settingsService;
    @Mock EstimateInputMapper estimateMapper;
    @Mock SiteVisitMapper siteVisitMapper;
    @Mock BookingEventRecorder eventRecorder;
    @Mock NotificationService notificationService;
    @Mock AuditLogService auditLogService;
    @Mock QuotationPdfService pdfService;

    private CommercialQuotationService service;
    private CommercialSettings settings;
    private Booking booking;

    private static UserPrincipal staff(long id, Permission... p) {
        return new UserPrincipal(id, "s" + id + "@t.test", "h", Role.STAFF, false, null, Set.of(p));
    }

    private final UserPrincipal preparer = staff(10, Permission.PREPARE_QUOTATIONS);
    private final UserPrincipal director = staff(20, Permission.APPROVE_COMMERCIAL_EXCEPTIONS);
    private final UserPrincipal technical = staff(30, Permission.PROVIDE_ESTIMATE_INPUT, Permission.SUPERVISE_PROJECTS);

    @BeforeEach
    void setUp() {
        service = new CommercialQuotationService(quotationRepository, bookingRepository, userRepository, siteVisitRepository,
                estimateInputRepository, eventRepository, revisionRepository, settingsService, new CommercialQuotationMapper(),
                estimateMapper, siteVisitMapper, eventRecorder, notificationService, auditLogService, new ObjectMapper().findAndRegisterModules(), pdfService);
        settings = CommercialSettings.builder().id((short) 1).build();   // nothing configured
        lenient().when(settingsService.load()).thenReturn(settings);
        User customer = User.builder().id(1L).fullName("Cust").role(Role.CUSTOMER).build();
        booking = Booking.builder().id(5L).customer(customer).status(BookingStatus.PENDING_ASSIGNMENT).build();
        lenient().when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        lenient().when(userRepository.getReferenceById(any())).thenAnswer(i -> User.builder().id(i.getArgument(0)).fullName("u").build());
        lenient().when(userRepository.findByRoleIn(any(), any())).thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));
        lenient().when(quotationRepository.save(any(Quotation.class))).thenAnswer(i -> {
            Quotation q = i.getArgument(0);
            if (q.getId() == null) q.setId(70L);
            return q;
        });
    }

    private SaveCommercialQuotationRequest request(String cost, String margin, String discount, String customerLine, String special) {
        return new SaveCommercialQuotationRequest(null, null, null, special,
                margin == null ? null : new BigDecimal(margin), discount == null ? null : new BigDecimal(discount),
                List.of(new CostLineRequest(CostCategory.MATERIAL, "Wood", null, null, null, new BigDecimal(cost), null)),
                List.of(new QuotationLineItemRequest("Work", null, null, null, new BigDecimal(customerLine))));
    }

    private Quotation draft(SaveCommercialQuotationRequest r) {
        when(quotationRepository.findByBookingId(5L)).thenReturn(Optional.empty());
        service.saveDraft(preparer, 5L, r);
        ArgumentCaptorHolder.q = lastSaved();
        return ArgumentCaptorHolder.q;
    }

    private static final class ArgumentCaptorHolder { static Quotation q; }

    private Quotation lastSaved() {
        var captor = org.mockito.ArgumentCaptor.forClass(Quotation.class);
        verify(quotationRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    private void load(Quotation q) {
        lenient().when(quotationRepository.findById(q.getId())).thenReturn(Optional.of(q));
        lenient().when(quotationRepository.findByBookingId(5L)).thenReturn(Optional.of(q));
    }

    // ------------------------------------------------------------------ authoring

    @Test
    void onlyAPreparerMayAuthor() {
        var r = request("80000", "20", null, "100000", null);
        assertThatThrownBy(() -> service.saveDraft(technical, 5L, r)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.saveDraft(director, 5L, r)).isInstanceOf(UnauthorizedActionException.class);
        verify(quotationRepository, never()).save(any());
    }

    @Test
    void marginIsGrossMarginOnSellingPriceAndDiscountIsAnExplicitNegativeLine() {
        Quotation q = draft(request("80000", "20", "5", "100000", null));
        assertThat(q.getListPrice()).isEqualByComparingTo("100000.00");
        assertThat(q.getDiscountAmount()).isEqualByComparingTo("5000.00");
        assertThat(q.getTotalAmount()).isEqualByComparingTo("95000.00");
        assertThat(q.getLineItems()).anyMatch(l -> l.getKind() == LineKind.DISCOUNT && l.getAmount().compareTo(new BigDecimal("-5000.00")) == 0);
        assertThat(q.getLineItems().stream().map(l -> l.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("95000.00");
    }

    @Test
    void anEditClearsAnEarlierApproval() {
        Quotation q = draft(request("80000", "20", null, "100000", null));
        q.setApprovalStatus(ApprovalStatus.APPROVED);
        load(q);
        service.saveDraft(preparer, 5L, request("80000", "20", null, "100000", "extra credit"));
        assertThat(q.getApprovalStatus()).isEqualTo(ApprovalStatus.NONE);
        assertThat(q.getApprovalDecidedBy()).isNull();
    }

    @Test
    void anAcceptedQuotationCannotBeEditedOrRevised() {
        Quotation q = draft(request("80000", "20", null, "100000", null));
        q.setStatus(QuotationStatus.ACCEPTED);
        load(q);
        assertThatThrownBy(() -> service.saveDraft(preparer, 5L, request("1", "20", null, "1.25", null)))
                .isInstanceOf(InvalidStateTransitionException.class).hasMessageContaining("change order");
        assertThatThrownBy(() -> service.revise(preparer, q.getId(), "x"))
                .isInstanceOf(InvalidStateTransitionException.class).hasMessageContaining("change order");
        assertThat(q.getRevision()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ approval

    @Test
    void withNoLimitsConfiguredSubmissionNeedsApprovalAndSendIsBlocked() {
        Quotation q = draft(request("80000", "20", null, "100000", null));
        load(q);
        var resp = service.submitForApproval(preparer, q.getId());
        assertThat(q.getApprovalStatus()).isEqualTo(ApprovalStatus.PENDING);
        assertThat(q.getApprovalReasons()).contains("minimum margin has not been configured");
        assertThat(resp.workflowStatus()).isEqualTo("PENDING_APPROVAL");
        assertThatThrownBy(() -> service.send(preparer, q.getId())).isInstanceOf(InvalidStateTransitionException.class);
        assertThat(q.getStatus()).isEqualTo(QuotationStatus.DRAFT);
    }

    @Test
    void sendingWithoutEverSubmittingIsStillBlockedWhenLimitsAreMissing() {
        Quotation q = draft(request("80000", "20", null, "100000", null));
        load(q);
        assertThatThrownBy(() -> service.send(preparer, q.getId()))
                .isInstanceOf(InvalidStateTransitionException.class).hasMessageContaining("Director");
        verify(eventRecorder, never()).recordQuotationSent(any());
    }

    @Test
    void withinConfiguredLimitsNoApprovalIsNeededAndItSendsWithAFrozenRevision() {
        settings.setMinMarginPercent(new BigDecimal("15"));
        settings.setMaxDiscountPercent(new BigDecimal("5"));
        Quotation q = draft(request("80000", "20", null, "100000", null));
        load(q);
        service.submitForApproval(preparer, q.getId());
        assertThat(q.getApprovalStatus()).isEqualTo(ApprovalStatus.NOT_REQUIRED);
        CommercialQuotationResponse sent = service.send(preparer, q.getId());
        assertThat(sent.status()).isEqualTo(QuotationStatus.SENT);
        verify(revisionRepository).save(any());
        verify(eventRecorder).recordQuotationSent(booking);
    }

    @Test
    void marginTurnedBelowTheMinimumByADiscountNeedsApprovalEvenIfTheListMarginIsFine() {
        settings.setMinMarginPercent(new BigDecimal("18"));
        settings.setMaxDiscountPercent(new BigDecimal("10"));
        Quotation q = draft(request("80000", "20", "5", "100000", null));
        load(q);
        service.submitForApproval(preparer, q.getId());
        assertThat(q.getApprovalStatus()).isEqualTo(ApprovalStatus.PENDING);
        assertThat(q.getApprovalReasons()).contains("below");
    }

    @Test
    void onlyADirectorDecidesAndNeverOnTheirOwnQuotationUnlessAllowed() {
        Quotation q = draft(request("80000", "20", null, "100000", null));
        load(q);
        service.submitForApproval(preparer, q.getId());
        assertThatThrownBy(() -> service.decide(preparer, q.getId(), true, "ok")).isInstanceOf(UnauthorizedActionException.class);

        UserPrincipal preparerWhoIsAlsoDirector = staff(10, Permission.PREPARE_QUOTATIONS, Permission.APPROVE_COMMERCIAL_EXCEPTIONS);
        assertThatThrownBy(() -> service.decide(preparerWhoIsAlsoDirector, q.getId(), true, "ok"))
                .isInstanceOf(UnauthorizedActionException.class).hasMessageContaining("another approver");

        settings.setSelfApprovalAllowed(Boolean.TRUE);
        service.decide(preparerWhoIsAlsoDirector, q.getId(), true, "explicitly allowed");
        assertThat(q.getApprovalStatus()).isEqualTo(ApprovalStatus.APPROVED);
    }

    @Test
    void aRejectionNeedsAReasonAndApprovalThenAllowsSending() {
        Quotation q = draft(request("80000", "20", null, "100000", null));
        load(q);
        service.submitForApproval(preparer, q.getId());
        assertThatThrownBy(() -> service.decide(director, q.getId(), false, " ")).isInstanceOf(IllegalArgumentException.class);
        service.decide(director, q.getId(), true, "fine");
        assertThat(q.getApprovalDecidedBy().getId()).isEqualTo(20L);
        assertThat(q.getApprovalDecidedAt()).isNotNull();
        assertThat(service.send(preparer, q.getId()).status()).isEqualTo(QuotationStatus.SENT);
    }

    @Test
    void aRejectedQuotationCannotBeSent() {
        Quotation q = draft(request("80000", "20", null, "100000", null));
        load(q);
        service.submitForApproval(preparer, q.getId());
        service.decide(director, q.getId(), false, "too low");
        assertThatThrownBy(() -> service.send(preparer, q.getId())).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void customerLinesThatDoNotAddUpToThePriceCannotBeSubmitted() {
        Quotation q = draft(request("80000", "20", null, "90000", null));
        load(q);
        assertThatThrownBy(() -> service.submitForApproval(preparer, q.getId()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("must match");
    }

    // ------------------------------------------------------------------ revision

    @Test
    void reviseReopensASentQuotationAsTheNextRevisionAndClearsApproval() {
        settings.setMinMarginPercent(new BigDecimal("15"));
        Quotation q = draft(request("80000", "20", null, "100000", null));
        load(q);
        service.submitForApproval(preparer, q.getId());
        service.send(preparer, q.getId());
        service.revise(preparer, q.getId(), "customer asked");
        assertThat(q.getRevision()).isEqualTo(2);
        assertThat(q.getStatus()).isEqualTo(QuotationStatus.DRAFT);
        assertThat(q.getApprovalStatus()).isEqualTo(ApprovalStatus.NONE);
    }

    @Test
    void staffWithoutTheRightPermissionCannotReadOrAct() {
        assertThatThrownBy(() -> service.workspace(technical, 5L)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.pendingApprovals(preparer)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.submitForApproval(director, 1L)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.send(technical, 1L)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.revise(technical, 1L, null)).isInstanceOf(UnauthorizedActionException.class);
    }
}
