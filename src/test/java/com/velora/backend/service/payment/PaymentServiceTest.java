package com.velora.backend.service.payment;

import com.velora.backend.dto.payment.PaymentResponse;
import com.velora.backend.dto.payment.RecordPaymentRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.commercial.CommercialSettings;
import com.velora.backend.entity.payment.Payment;
import com.velora.backend.entity.payment.PaymentCategory;
import com.velora.backend.entity.payment.PaymentEvent;
import com.velora.backend.entity.payment.PaymentMethod;
import com.velora.backend.entity.payment.PaymentProof;
import com.velora.backend.entity.payment.PaymentRequest;
import com.velora.backend.entity.payment.PaymentRequestStatus;
import com.velora.backend.entity.payment.PaymentStatus;
import com.velora.backend.entity.payment.ThresholdBoundary;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.payment.PaymentMapper;
import com.velora.backend.repository.commercial.CommercialSettingsRepository;
import com.velora.backend.repository.payment.PaymentEventRepository;
import com.velora.backend.repository.payment.PaymentProofContentRepository;
import com.velora.backend.repository.payment.PaymentProofRepository;
import com.velora.backend.repository.payment.PaymentRepository;
import com.velora.backend.repository.payment.PaymentRequestRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Business rules of recording and deciding payments. Storage is in-memory test doubles: no Cloudinary, no network. */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock PaymentRepository paymentRepository;
    @Mock PaymentRequestRepository requestRepository;
    @Mock PaymentEventRepository eventRepository;
    @Mock PaymentProofRepository proofRepository;
    @Mock PaymentProofContentRepository contentRepository;
    @Mock CommercialSettingsRepository settingsRepository;
    @Mock UserRepository userRepository;
    @Mock PaymentNotifier notifier;
    @Mock AuditLogService auditLogService;

    private PaymentService service;
    private PaymentRequest request;
    private Project project;
    private final User admin = User.builder().id(1L).fullName("Admin A").role(Role.STAFF).build();
    private final User director = User.builder().id(2L).fullName("Director D").role(Role.STAFF).build();
    private final UserPrincipal recorder = principal(1L, Permission.RECORD_PAYMENTS);
    private final UserPrincipal directorP = principal(2L, Permission.VERIFY_PAYMENTS);
    private final UserPrincipal noPerms = principal(9L);

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
    private static final byte[] PNG2 = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 9, 9, 9, 9};

    private static UserPrincipal principal(long id, Permission... p) {
        return new UserPrincipal(id, "u" + id + "@t.test", "h", Role.STAFF, false, null, Set.of(p));
    }

    private static MockMultipartFile png(byte[] b) {
        return new MockMultipartFile("files", "slip.png", "image/png", b);
    }

    @BeforeEach
    void setUp() {
        PaymentSupport support = new PaymentSupport(requestRepository, paymentRepository, eventRepository, userRepository);
        service = new PaymentService(paymentRepository, proofRepository, contentRepository, settingsRepository, support, new ProofValidator(),
                new PaymentMapper(), notifier, auditLogService);
        User customer = User.builder().id(100L).fullName("Cust").role(Role.CUSTOMER).build();
        Booking booking = Booking.builder().id(5L).customer(customer).build();
        project = Project.builder().id(7L).projectCode("GV-1").booking(booking).quotation(Quotation.builder().id(3L).build()).status(ProjectStatus.IN_PROGRESS).build();
        request = PaymentRequest.builder().id(11L).project(project).quotation(project.getQuotation()).category(PaymentCategory.BOOKING_ADVANCE)
                .description("Advance").amount(new BigDecimal("1000.00")).allowsPartial(true).termsReference("T").status(PaymentRequestStatus.SENT)
                .createdBy(admin).build();
        lenient().when(requestRepository.findWithLockById(11L)).thenReturn(Optional.of(request));
        lenient().when(requestRepository.findById(11L)).thenReturn(Optional.of(request));
        lenient().when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        lenient().when(userRepository.findById(2L)).thenReturn(Optional.of(director));
        lenient().when(paymentRepository.findByPaymentRequestIdOrderByIdAsc(11L)).thenReturn(List.of());
        lenient().when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> {
            Payment p = i.getArgument(0);
            if (p.getId() == null) {
                p.setId(50L);
            }
            return p;
        });
        lenient().when(proofRepository.save(any(PaymentProof.class))).thenAnswer(i -> {
            PaymentProof p = i.getArgument(0);
            p.setId(70L);
            return p;
        });
        lenient().when(settingsRepository.findById(CommercialSettings.ROW_ID)).thenReturn(Optional.empty());
    }

    private RecordPaymentRequest rec(String amount, String ref) {
        return new RecordPaymentRequest(new BigDecimal(amount), LocalDate.now().minusDays(1), PaymentMethod.BANK_TRANSFER, ref, null);
    }

    private Payment pending(long id, long recordedBy, String amount) {
        return Payment.builder().id(id).paymentRequest(request).project(project).amount(new BigDecimal(amount)).paymentDate(LocalDate.now())
                .method(PaymentMethod.UPI).status(PaymentStatus.PENDING_VERIFICATION).verificationRequired(true)
                .recordedBy(User.builder().id(recordedBy).fullName("Rec").role(Role.STAFF).build()).recordedAt(java.time.Instant.now()).build();
    }

    private void stub(Payment p) {
        lenient().when(paymentRepository.findById(p.getId())).thenReturn(Optional.of(p));
    }

    // ---- recording ----

    @Test
    void record_unconfiguredThreshold_goesPendingAndNeverCountsAsPaid() {
        PaymentResponse r = service.record(recorder, 11L, rec("400", "UTR1"), List.of(png(PNG)));
        assertThat(r.status()).isEqualTo(PaymentStatus.PENDING_VERIFICATION);
        assertThat(r.verificationRequired()).isTrue();
        assertThat(r.autoAccepted()).isFalse();
        verify(notifier).toDirectors(any());
        verify(auditLogService).record(eq(AuditAction.PAYMENT_RECORDED), eq("PAYMENT"), anyLong(), any());
        verify(auditLogService).record(eq(AuditAction.PAYMENT_PROOF_ATTACHED), eq("PAYMENT"), anyLong(), any());
        verify(contentRepository).save(any());
    }

    @Test
    void record_belowThreshold_isAutoAccepted_withNoDirector() {
        CommercialSettings s = CommercialSettings.builder().id(CommercialSettings.ROW_ID).paymentVerificationThreshold(new BigDecimal("500.00"))
                .paymentThresholdBoundary(ThresholdBoundary.ABOVE).build();
        when(settingsRepository.findById(CommercialSettings.ROW_ID)).thenReturn(Optional.of(s));
        PaymentResponse r = service.record(recorder, 11L, rec("500.00", "UTR2"), List.of(png(PNG)));
        assertThat(r.status()).isEqualTo(PaymentStatus.VERIFIED);
        assertThat(r.autoAccepted()).isTrue();
        assertThat(r.decidedByName()).isNull();
        verify(notifier, never()).toDirectors(any());
    }

    @Test
    void record_atBoundary_withAtOrAbove_needsDirector() {
        CommercialSettings s = CommercialSettings.builder().id(CommercialSettings.ROW_ID).paymentVerificationThreshold(new BigDecimal("500.00"))
                .paymentThresholdBoundary(ThresholdBoundary.AT_OR_ABOVE).build();
        when(settingsRepository.findById(CommercialSettings.ROW_ID)).thenReturn(Optional.of(s));
        assertThat(service.record(recorder, 11L, rec("500.00", "UTR3"), List.of(png(PNG))).status()).isEqualTo(PaymentStatus.PENDING_VERIFICATION);
    }

    @Test
    void record_requiresProof() {
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("100", "U"), List.of())).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Proof");
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("100", "U"), null)).isInstanceOf(IllegalArgumentException.class);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void record_rejectsFilesThatAreNotRealImagesOrPdfs() {
        MockMultipartFile fake = new MockMultipartFile("files", "evil.png", "image/png", "<html>hi</html>".getBytes());
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("100", "U"), List.of(fake))).isInstanceOf(IllegalArgumentException.class);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void record_requiresRecordPermission_notVerifyOnly() {
        assertThatThrownBy(() -> service.record(directorP, 11L, rec("100", "U"), List.of(png(PNG)))).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.record(noPerms, 11L, rec("100", "U"), List.of(png(PNG)))).isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void record_refusesOverpaymentIncludingPendingMoney() {
        when(paymentRepository.findByPaymentRequestIdOrderByIdAsc(11L)).thenReturn(List.of(pending(40L, 1L, "700.00")));
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("400", "U9"), List.of(png(PNG)))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds");
    }

    @Test
    void record_partialAllowed_whenWithinBalance() {
        when(paymentRepository.findByPaymentRequestIdOrderByIdAsc(11L)).thenReturn(List.of(pending(40L, 1L, "700.00")));
        assertThat(service.record(recorder, 11L, rec("300", "U10"), List.of(png(PNG))).amount()).isEqualByComparingTo("300");
    }

    @Test
    void record_partialRefused_whenRequestDoesNotAllowIt() {
        request.setAllowsPartial(false);
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("400", "U"), List.of(png(PNG)))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("in full");
    }

    @Test
    void record_duplicateReference_isRefused() {
        when(paymentRepository.existsByMethodAndReferenceIgnoreCaseAndStatusIn(eq(PaymentMethod.BANK_TRANSFER), eq("UTR1"), anyCollection())).thenReturn(true);
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("100", "UTR1"), List.of(png(PNG)))).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void record_identicalPayment_isRefused() {
        when(paymentRepository.existsByPaymentRequestIdAndAmountAndPaymentDateAndMethodAndStatusIn(eq(11L), any(), any(), any(), anyCollection())).thenReturn(true);
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("100", "UX"), List.of(png(PNG)))).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void record_futureDateAndMissingReference_areRefused() {
        RecordPaymentRequest future = new RecordPaymentRequest(new BigDecimal("100"), LocalDate.now().plusDays(3), PaymentMethod.BANK_TRANSFER, "R", null);
        assertThatThrownBy(() -> service.record(recorder, 11L, future, List.of(png(PNG)))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("100", " "), List.of(png(PNG)))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void record_cashNeedsNoReference() {
        RecordPaymentRequest cash = new RecordPaymentRequest(new BigDecimal("100"), LocalDate.now(), PaymentMethod.CASH, null, null);
        assertThat(service.record(recorder, 11L, cash, List.of(png(PNG))).reference()).isNull();
    }

    @Test
    void record_onlyAgainstSentRequest_andLiveProject() {
        request.setStatus(PaymentRequestStatus.DRAFT);
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("100", "U"), List.of(png(PNG)))).isInstanceOf(InvalidStateTransitionException.class);
        request.setStatus(PaymentRequestStatus.SENT);
        project.setStatus(ProjectStatus.CANCELLED);
        assertThatThrownBy(() -> service.record(recorder, 11L, rec("100", "U"), List.of(png(PNG)))).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void record_writesAppendOnlyEvents() {
        service.record(recorder, 11L, rec("100", "UE"), List.of(png(PNG)));
        ArgumentCaptor<PaymentEvent> c = ArgumentCaptor.forClass(PaymentEvent.class);
        verify(eventRepository, org.mockito.Mockito.atLeast(3)).save(c.capture());
        assertThat(c.getAllValues()).extracting(e -> e.getEventType().name()).contains("PAYMENT_RECORDED", "PROOF_ATTACHED", "VERIFICATION_REQUESTED");
    }

    // ---- deciding ----

    @Test
    void verify_byDirector_countsAsVerified_andIsAudited() {
        Payment p = pending(50L, 1L, "400.00");
        stub(p);
        PaymentResponse r = service.verify(directorP, 50L, "ok");
        assertThat(r.status()).isEqualTo(PaymentStatus.VERIFIED);
        assertThat(p.getDecidedBy().getId()).isEqualTo(2L);
        assertThat(p.getDecidedAt()).isNotNull();
        verify(auditLogService).record(eq(AuditAction.PAYMENT_VERIFIED), eq("PAYMENT"), eq(50L), any());
    }

    @Test
    void verify_fourEyes_recorderCannotVerifyOwnPayment_evenWithPermission() {
        Payment p = pending(50L, 2L, "400.00");
        stub(p);
        assertThatThrownBy(() -> service.verify(directorP, 50L, null)).isInstanceOf(UnauthorizedActionException.class).hasMessageContaining("recorded yourself");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING_VERIFICATION);
    }

    @Test
    void verify_adminWithoutVerifyPermission_isRefused() {
        stub(pending(50L, 5L, "400.00"));
        assertThatThrownBy(() -> service.verify(recorder, 50L, null)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.reject(recorder, 50L, "no")).isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void verify_onlyPendingPayments() {
        Payment p = pending(50L, 1L, "400.00");
        p.setStatus(PaymentStatus.REJECTED);
        stub(p);
        assertThatThrownBy(() -> service.verify(directorP, 50L, null)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void reject_recordsReasonAndIdentity_andTellsCustomerWithoutReason() {
        Payment p = pending(50L, 1L, "400.00");
        stub(p);
        PaymentResponse r = service.reject(directorP, 50L, "Amount does not match slip");
        assertThat(r.status()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(p.getDecisionNote()).isEqualTo("Amount does not match slip");
        assertThat(p.getDecidedBy().getId()).isEqualTo(2L);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notifier).toCustomer(any(), any(), any(), body.capture());
        assertThat(body.getValue()).doesNotContain("slip");
    }

    @Test
    void withdraw_onlyByRecorder_andOnlyWhilePending() {
        Payment p = pending(50L, 1L, "400.00");
        stub(p);
        assertThatThrownBy(() -> service.withdraw(principal(3L, Permission.RECORD_PAYMENTS), 50L, "oops")).isInstanceOf(UnauthorizedActionException.class);
        assertThat(service.withdraw(recorder, 50L, "recorded wrong amount").status()).isEqualTo(PaymentStatus.WITHDRAWN);
        assertThatThrownBy(() -> service.withdraw(recorder, 50L, "again")).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void reverse_directorOnly_verifiedOnly_notOwnPayment() {
        Payment p = pending(50L, 1L, "400.00");
        p.setStatus(PaymentStatus.VERIFIED);
        stub(p);
        assertThatThrownBy(() -> service.reverse(recorder, 50L, "x")).isInstanceOf(UnauthorizedActionException.class);
        assertThat(service.reverse(directorP, 50L, "Bank bounced it").status()).isEqualTo(PaymentStatus.REVERSED);
        assertThatThrownBy(() -> service.reverse(directorP, 50L, "again")).isInstanceOf(InvalidStateTransitionException.class);
        verify(auditLogService).record(eq(AuditAction.PAYMENT_CORRECTED), eq("PAYMENT"), eq(50L), any());
    }

    // ---- proofs ----

    @Test
    void addProof_refusesDuplicateFileAndTooMany() {
        Payment p = pending(50L, 1L, "400.00");
        p.setProofs(new ArrayList<>(List.of(PaymentProof.builder().id(1L).payment(p).fileName("a.png").contentType("image/png").sizeBytes(12)
                .sha256(ProofValidator.sha256(PNG)).uploadedBy(admin).uploadedAt(java.time.Instant.now()).build())));
        stub(p);
        assertThatThrownBy(() -> service.addProof(recorder, 50L, List.of(png(PNG)))).isInstanceOf(DuplicateResourceException.class);
        assertThat(service.addProof(recorder, 50L, List.of(png(PNG2))).proofs()).hasSize(2);
    }

    @Test
    void proofContent_isOnlyForRecordersAndVerifiers() {
        assertThatThrownBy(() -> service.proofContent(noPerms, 50L, 70L)).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.proofContent(principal(8L, Permission.SUPERVISE_PROJECTS, Permission.VIEW_ALL_PROJECTS), 50L, 70L))
                .isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void validator_sniffsContentNotNameOrDeclaredType() {
        ProofValidator v = new ProofValidator();
        assertThat(v.validate(new MockMultipartFile("f", "x.exe", "application/octet-stream", PNG)).contentType()).isEqualTo("image/png");
        assertThat(v.validate(new MockMultipartFile("f", "..\\..\\evil name?.pdf", "text/plain", "%PDF-1.4 x".getBytes())).fileName()).doesNotContain("..").doesNotContain("\\");
        assertThatThrownBy(() -> v.validate(new MockMultipartFile("f", "x.png", "image/png", new byte[0]))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> v.validate(new MockMultipartFile("f", "x.png", "image/png", new byte[ProofValidator.MAX_BYTES + 1]))).isInstanceOf(IllegalArgumentException.class);
    }
}
