package com.velora.backend.service.payment;

import com.velora.backend.dto.payment.CreatePaymentRequestRequest;
import com.velora.backend.dto.payment.CustomerPaymentsResponse;
import com.velora.backend.dto.payment.UpdatePaymentRequestRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.payment.Payment;
import com.velora.backend.entity.payment.PaymentCategory;
import com.velora.backend.entity.payment.PaymentMethod;
import com.velora.backend.entity.payment.PaymentRequest;
import com.velora.backend.entity.payment.PaymentRequestStatus;
import com.velora.backend.entity.payment.PaymentStatus;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.payment.PaymentMapper;
import com.velora.backend.repository.payment.PaymentEventRepository;
import com.velora.backend.repository.payment.PaymentRepository;
import com.velora.backend.repository.payment.PaymentRequestRepository;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.project.AdvancePaymentGate;
import com.velora.backend.service.project.PaymentLedgerGate;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentRequestServiceTest {

    @Mock PaymentRequestRepository requestRepository;
    @Mock PaymentRepository paymentRepository;
    @Mock PaymentEventRepository eventRepository;
    @Mock ProjectRepository projectRepository;
    @Mock UserRepository userRepository;
    @Mock PaymentNotifier notifier;
    @Mock AuditLogService auditLogService;
    @Mock AdvancePaymentGate gate;

    private PaymentRequestService service;
    private Project project;
    private Quotation quotation;
    private final User admin = User.builder().id(1L).fullName("Admin A").role(Role.STAFF).build();
    private final User customer = User.builder().id(100L).fullName("Cust").role(Role.CUSTOMER).build();
    private final UserPrincipal recorder = principal(1L, Permission.RECORD_PAYMENTS);
    private final UserPrincipal director = principal(2L, Permission.RECORD_PAYMENTS, Permission.MANAGE_PAYMENT_TERMS);

    private static UserPrincipal principal(long id, Permission... p) {
        return new UserPrincipal(id, "u" + id + "@t.test", "h", Role.STAFF, false, null, Set.of(p));
    }

    @BeforeEach
    void setUp() {
        PaymentSupport support = new PaymentSupport(requestRepository, paymentRepository, eventRepository, userRepository);
        service = new PaymentRequestService(requestRepository, paymentRepository, eventRepository, projectRepository, support, new PaymentMapper(),
                notifier, auditLogService, gate);
        quotation = Quotation.builder().id(3L).status(QuotationStatus.ACCEPTED).totalAmount(new BigDecimal("10000.00")).paymentTerms("30% advance").build();
        project = Project.builder().id(7L).projectCode("GV-1").booking(Booking.builder().id(5L).customer(customer).build()).quotation(quotation)
                .status(ProjectStatus.IN_PROGRESS).build();
        lenient().when(projectRepository.findWithLockById(7L)).thenReturn(Optional.of(project));
        lenient().when(projectRepository.findById(7L)).thenReturn(Optional.of(project));
        lenient().when(projectRepository.findByBookingId(5L)).thenReturn(Optional.of(project));
        lenient().when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        lenient().when(userRepository.findById(2L)).thenReturn(Optional.of(User.builder().id(2L).fullName("Director D").role(Role.STAFF).build()));
        lenient().when(requestRepository.findByProjectIdAndStatusNot(7L, PaymentRequestStatus.CANCELLED)).thenReturn(List.of());
        lenient().when(requestRepository.save(any(PaymentRequest.class))).thenAnswer(i -> {
            PaymentRequest r = i.getArgument(0);
            r.setId(11L);
            return r;
        });
        lenient().when(paymentRepository.findByPaymentRequestIdOrderByIdAsc(any())).thenReturn(List.of());
    }

    private CreatePaymentRequestRequest create(PaymentCategory c, String amount, String terms) {
        return new CreatePaymentRequestRequest(c, "desc", new BigDecimal(amount), false, terms, LocalDate.now().plusDays(5));
    }

    private PaymentRequest existing(long id, PaymentCategory c, String amount, PaymentRequestStatus st) {
        return PaymentRequest.builder().id(id).project(project).quotation(quotation).category(c).description("d").amount(new BigDecimal(amount))
                .termsReference("T").status(st).createdBy(admin).build();
    }

    @Test
    void create_copiesTermsFromAcceptedQuotation() {
        assertThat(service.create(recorder, 7L, create(PaymentCategory.BOOKING_ADVANCE, "3000", null)).termsReference()).isEqualTo("30% advance");
    }

    @Test
    void create_neverManufacturesTerms_whenQuotationHasNone() {
        quotation.setPaymentTerms(null);
        assertThatThrownBy(() -> service.create(recorder, 7L, create(PaymentCategory.BOOKING_ADVANCE, "3000", " "))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no payment terms");
        verify(requestRepository, never()).save(any());
    }

    @Test
    void create_adminCannotOverrideQuotationTerms_directorCan() {
        assertThatThrownBy(() -> service.create(recorder, 7L, create(PaymentCategory.BOOKING_ADVANCE, "3000", "10% advance"))).isInstanceOf(UnauthorizedActionException.class);
        assertThat(service.create(director, 7L, create(PaymentCategory.BOOKING_ADVANCE, "3000", "10% advance")).termsReference()).isEqualTo("10% advance");
    }

    @Test
    void create_requiresRecordPermission() {
        assertThatThrownBy(() -> service.create(principal(9L, Permission.VERIFY_PAYMENTS), 7L, create(PaymentCategory.MATERIAL_PROCUREMENT, "10", null)))
                .isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void create_refusesTotalAboveQuotation() {
        when(requestRepository.findByProjectIdAndStatusNot(7L, PaymentRequestStatus.CANCELLED))
                .thenReturn(List.of(existing(20L, PaymentCategory.MATERIAL_PROCUREMENT, "9000", PaymentRequestStatus.SENT)));
        assertThatThrownBy(() -> service.create(recorder, 7L, create(PaymentCategory.EXECUTION_MILESTONE, "1000.01", null))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("above the accepted quotation");
        assertThat(service.create(recorder, 7L, create(PaymentCategory.EXECUTION_MILESTONE, "1000.00", null)).amount()).isEqualByComparingTo("1000");
    }

    @Test
    void create_oneAdvanceAndOneFinalPerProject_cancelledDoNotCount() {
        when(requestRepository.findByProjectIdAndStatusNot(7L, PaymentRequestStatus.CANCELLED))
                .thenReturn(List.of(existing(20L, PaymentCategory.BOOKING_ADVANCE, "1000", PaymentRequestStatus.SENT)));
        assertThatThrownBy(() -> service.create(recorder, 7L, create(PaymentCategory.BOOKING_ADVANCE, "500", null))).isInstanceOf(DuplicateResourceException.class);
        assertThat(service.create(recorder, 7L, create(PaymentCategory.MATERIAL_PROCUREMENT, "500", null))).isNotNull();
    }

    @Test
    void create_refusesNonAcceptedQuotationAndCancelledProject() {
        quotation.setStatus(QuotationStatus.SENT);
        assertThatThrownBy(() -> service.create(recorder, 7L, create(PaymentCategory.BOOKING_ADVANCE, "10", null))).isInstanceOf(InvalidStateTransitionException.class);
        quotation.setStatus(QuotationStatus.ACCEPTED);
        project.setStatus(ProjectStatus.CANCELLED);
        assertThatThrownBy(() -> service.create(recorder, 7L, create(PaymentCategory.BOOKING_ADVANCE, "10", null))).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void update_onlyDraft_andTermsChangeIsDirectorOnly() {
        PaymentRequest r = existing(11L, PaymentCategory.MATERIAL_PROCUREMENT, "500", PaymentRequestStatus.DRAFT);
        when(requestRepository.findWithLockById(11L)).thenReturn(Optional.of(r));
        when(requestRepository.findById(11L)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.update(recorder, 11L, new UpdatePaymentRequestRequest("d", new BigDecimal("600"), false, "other terms", null)))
                .isInstanceOf(UnauthorizedActionException.class);
        assertThat(service.update(recorder, 11L, new UpdatePaymentRequestRequest("d2", new BigDecimal("600"), false, "T", null)).amount()).isEqualByComparingTo("600");
        r.setStatus(PaymentRequestStatus.SENT);
        assertThatThrownBy(() -> service.update(recorder, 11L, new UpdatePaymentRequestRequest("d", new BigDecimal("600"), false, "T", null)))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void send_movesDraftToSent_andNotifiesCustomer() {
        PaymentRequest r = existing(11L, PaymentCategory.MATERIAL_PROCUREMENT, "500", PaymentRequestStatus.DRAFT);
        when(requestRepository.findWithLockById(11L)).thenReturn(Optional.of(r));
        when(requestRepository.findById(11L)).thenReturn(Optional.of(r));
        assertThat(service.send(recorder, 11L).status()).isEqualTo(PaymentRequestStatus.SENT);
        verify(notifier).toCustomer(any(), any(), any(), any());
        assertThatThrownBy(() -> service.send(recorder, 11L)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void cancel_refusedWhilePendingOrVerifiedPaymentsExist() {
        PaymentRequest r = existing(11L, PaymentCategory.MATERIAL_PROCUREMENT, "500", PaymentRequestStatus.SENT);
        when(requestRepository.findWithLockById(11L)).thenReturn(Optional.of(r));
        when(requestRepository.findById(11L)).thenReturn(Optional.of(r));
        when(paymentRepository.existsByPaymentRequestIdAndStatusIn(org.mockito.ArgumentMatchers.eq(11L), org.mockito.ArgumentMatchers.anyCollection())).thenReturn(true);
        assertThatThrownBy(() -> service.cancel(recorder, 11L, "why")).isInstanceOf(InvalidStateTransitionException.class);
    }

    // ---- customer isolation and what the customer sees ----

    private Payment pay(long id, String amount, PaymentStatus st, PaymentRequest r) {
        return Payment.builder().id(id).paymentRequest(r).project(project).amount(new BigDecimal(amount)).paymentDate(LocalDate.now()).method(PaymentMethod.UPI)
                .reference("SECRET-REF").notes("internal note").status(st).verificationRequired(true).recordedBy(admin).recordedAt(Instant.now())
                .decisionNote("internal director reason").build();
    }

    @Test
    void customerView_showsOnlySentRequests_ownProjectOnly() {
        PaymentRequest sent = existing(11L, PaymentCategory.BOOKING_ADVANCE, "1000", PaymentRequestStatus.SENT);
        PaymentRequest draft = existing(12L, PaymentCategory.FINAL, "500", PaymentRequestStatus.DRAFT);
        when(requestRepository.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of(sent, draft));
        when(paymentRepository.findByPaymentRequestIdInOrderByIdAsc(List.of(11L))).thenReturn(List.of(
                pay(1L, "400", PaymentStatus.VERIFIED, sent), pay(2L, "300", PaymentStatus.PENDING_VERIFICATION, sent),
                pay(3L, "100", PaymentStatus.REJECTED, sent), pay(4L, "50", PaymentStatus.WITHDRAWN, sent)));
        CustomerPaymentsResponse r = service.customerView(100L, 5L);
        assertThat(r.requests()).hasSize(1);
        CustomerPaymentsResponse.Request row = r.requests().get(0);
        assertThat(row.paidAmount()).isEqualByComparingTo("400");
        assertThat(row.awaitingConfirmationAmount()).isEqualByComparingTo("300");
        assertThat(row.outstandingAmount()).isEqualByComparingTo("600");
        assertThat(row.status()).isEqualTo("PARTIALLY_PAID");
        assertThat(row.payments()).extracting(CustomerPaymentsResponse.Payment::state).containsExactly("RECEIVED", "AWAITING_CONFIRMATION", "NOT_ACCEPTED");
        assertThat(row.payments().get(0).receiptNumber()).isEqualTo("GV-RCT-000001");
        assertThat(row.payments().get(1).receiptNumber()).isNull();
        assertThat(r.toString()).doesNotContain("SECRET-REF").doesNotContain("internal").doesNotContain("Admin A");
    }

    @Test
    void customerView_otherCustomerGets404() {
        assertThatThrownBy(() -> service.customerView(101L, 5L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void overview_requiresReadPermission_andUnverifiedIsNotPaid() {
        assertThatThrownBy(() -> service.overview(principal(9L, Permission.SUPERVISE_PROJECTS), 7L)).isInstanceOf(UnauthorizedActionException.class);
        PaymentRequest sent = existing(11L, PaymentCategory.BOOKING_ADVANCE, "1000", PaymentRequestStatus.SENT);
        when(requestRepository.findByProjectIdOrderByIdAsc(7L)).thenReturn(List.of(sent));
        when(paymentRepository.findByPaymentRequestIdInOrderByIdAsc(List.of(11L))).thenReturn(List.of(pay(1L, "1000", PaymentStatus.PENDING_VERIFICATION, sent)));
        var o = service.overview(recorder, 7L);
        assertThat(o.paidTotal()).isEqualByComparingTo("0");
        assertThat(o.pendingVerificationTotal()).isEqualByComparingTo("1000");
        assertThat(o.outstandingTotal()).isEqualByComparingTo("1000");
    }

    // ---- execution gate ----

    @Test
    void gate_satisfiedOnlyByVerifiedPaymentsCoveringTheAdvance() {
        PaymentRequest adv = existing(11L, PaymentCategory.BOOKING_ADVANCE, "1000", PaymentRequestStatus.SENT);
        PaymentLedgerGate real = new PaymentLedgerGate(requestRepository, paymentRepository);
        when(requestRepository.findByProjectIdAndCategoryAndStatus(7L, PaymentCategory.BOOKING_ADVANCE, PaymentRequestStatus.SENT)).thenReturn(List.of(adv));
        when(paymentRepository.findByPaymentRequestIdOrderByIdAsc(11L)).thenReturn(List.of(pay(1L, "1000", PaymentStatus.PENDING_VERIFICATION, adv)));
        assertThat(real.isSatisfied(project)).isFalse();
        when(paymentRepository.findByPaymentRequestIdOrderByIdAsc(11L)).thenReturn(List.of(pay(1L, "999.99", PaymentStatus.VERIFIED, adv)));
        assertThat(real.isSatisfied(project)).isFalse();
        when(paymentRepository.findByPaymentRequestIdOrderByIdAsc(11L)).thenReturn(List.of(pay(1L, "600", PaymentStatus.VERIFIED, adv), pay(2L, "400", PaymentStatus.VERIFIED, adv),
                pay(3L, "100", PaymentStatus.REVERSED, adv)));
        assertThat(real.isSatisfied(project)).isTrue();
        when(paymentRepository.findByPaymentRequestIdOrderByIdAsc(11L)).thenReturn(List.of(pay(1L, "1000", PaymentStatus.REVERSED, adv)));
        assertThat(real.isSatisfied(project)).isFalse();
    }

    @Test
    void gate_notSatisfiedWithoutASentAdvanceRequest() {
        PaymentLedgerGate real = new PaymentLedgerGate(requestRepository, paymentRepository);
        when(requestRepository.findByProjectIdAndCategoryAndStatus(7L, PaymentCategory.BOOKING_ADVANCE, PaymentRequestStatus.SENT)).thenReturn(List.of());
        assertThat(real.isSatisfied(project)).isFalse();
    }
}
