package com.velora.backend.controller.payment;

import com.velora.backend.dto.payment.CreatePaymentRequestRequest;
import com.velora.backend.dto.payment.CustomerPaymentsResponse;
import com.velora.backend.dto.payment.PaymentHistoryResponse;
import com.velora.backend.dto.payment.PaymentNoteRequest;
import com.velora.backend.dto.payment.PaymentRequestResponse;
import com.velora.backend.dto.payment.PaymentResponse;
import com.velora.backend.dto.payment.ProjectPaymentsResponse;
import com.velora.backend.dto.payment.RecordPaymentRequest;
import com.velora.backend.dto.payment.UpdatePaymentRequestRequest;
import com.velora.backend.dto.payment.UpdateVerificationSettingsRequest;
import com.velora.backend.dto.payment.VerificationSettingsResponse;
import com.velora.backend.dto.payment.VerifyPaymentRequest;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.payment.PaymentRequestService;
import com.velora.backend.service.payment.PaymentService;
import com.velora.backend.service.payment.PaymentVerificationSettingsService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Payments (internal). The gate here is coarse (ADMIN/STAFF); the exact permission (record vs verify), the four-eyes rule
 * and every state rule are decided in the services so no caller can bypass them.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
@Tag(name = "Payments", description = "Payment requests, recorded payments with proof, Director verification (internal)")
public class PaymentController {

    private static final int MAX_PAGE_SIZE = 50;

    private final PaymentRequestService requestService;
    private final PaymentService paymentService;
    private final PaymentVerificationSettingsService settingsService;

    @GetMapping("/projects/{projectId}/payments")
    @Operation(summary = "Money overview of a project: requests, payments, totals (only verified payments count as paid)")
    public ResponseEntity<ProjectPaymentsResponse> overview(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId) {
        return ResponseEntity.ok(requestService.overview(p, projectId));
    }

    @GetMapping("/projects/{projectId}/payments/history")
    @Operation(summary = "Append-only payment history of a project")
    public ResponseEntity<PaymentHistoryResponse> history(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId) {
        return ResponseEntity.ok(requestService.history(p, projectId));
    }

    @PostMapping("/projects/{projectId}/payment-requests")
    @Operation(summary = "Create a draft payment request against the accepted quotation")
    public ResponseEntity<PaymentRequestResponse> create(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId,
                                                         @Valid @RequestBody CreatePaymentRequestRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(requestService.create(p, projectId, body));
    }

    @PutMapping("/payment-requests/{id}")
    @Operation(summary = "Edit a draft payment request")
    public ResponseEntity<PaymentRequestResponse> update(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                         @Valid @RequestBody UpdatePaymentRequestRequest body) {
        return ResponseEntity.ok(requestService.update(p, id, body));
    }

    @PostMapping("/payment-requests/{id}/send")
    @Operation(summary = "Send a draft request to the customer")
    public ResponseEntity<PaymentRequestResponse> send(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(requestService.send(p, id));
    }

    @PostMapping("/payment-requests/{id}/cancel")
    @Operation(summary = "Cancel a request that has no pending or verified payments")
    public ResponseEntity<PaymentRequestResponse> cancel(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                         @Valid @RequestBody PaymentNoteRequest body) {
        return ResponseEntity.ok(requestService.cancel(p, id, body.note()));
    }

    @PostMapping(value = "/payment-requests/{id}/payments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Record a payment received outside the system. Proof file(s) are required")
    public ResponseEntity<PaymentResponse> record(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                  @Valid @RequestPart("data") RecordPaymentRequest data,
                                                  @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentService.record(p, id, data, files));
    }

    @GetMapping("/payments/{id}")
    public ResponseEntity<PaymentResponse> get(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(paymentService.get(p, id));
    }

    @PostMapping(value = "/payments/{id}/proofs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Add proof to a payment that is still waiting for verification")
    public ResponseEntity<PaymentResponse> addProof(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                    @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return ResponseEntity.ok(paymentService.addProof(p, id, files));
    }

    @GetMapping("/payments/{id}/proofs/{proofId}/content")
    @Operation(summary = "Stream a proof file to an authorised staff member. Never publicly addressable")
    public ResponseEntity<byte[]> proof(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @PathVariable Long proofId) {
        PaymentService.ProofFile f = paymentService.proofContent(p, id, proofId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(f.fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox; default-src 'none'; img-src 'self' data:; style-src 'unsafe-inline'")
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(f.bytes());
    }

    @PostMapping("/payments/{id}/verify")
    @Operation(summary = "Director verifies a pending payment (never the person who recorded it)")
    public ResponseEntity<PaymentResponse> verify(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                  @Valid @RequestBody(required = false) VerifyPaymentRequest body) {
        return ResponseEntity.ok(paymentService.verify(p, id, body == null ? null : body.note()));
    }

    @PostMapping("/payments/{id}/reject")
    @Operation(summary = "Director rejects a pending payment. A reason is required")
    public ResponseEntity<PaymentResponse> reject(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @Valid @RequestBody PaymentNoteRequest body) {
        return ResponseEntity.ok(paymentService.reject(p, id, body.note()));
    }

    @PostMapping("/payments/{id}/withdraw")
    @Operation(summary = "Recorder withdraws their own pending payment. A reason is required")
    public ResponseEntity<PaymentResponse> withdraw(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @Valid @RequestBody PaymentNoteRequest body) {
        return ResponseEntity.ok(paymentService.withdraw(p, id, body.note()));
    }

    @PostMapping("/payments/{id}/reverse")
    @Operation(summary = "Director reverses a verified payment. A reason is required")
    public ResponseEntity<PaymentResponse> reverse(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @Valid @RequestBody PaymentNoteRequest body) {
        return ResponseEntity.ok(paymentService.reverse(p, id, body.note()));
    }

    @GetMapping("/payments/verification-queue")
    @Operation(summary = "Payments waiting for a Director, oldest first")
    public ResponseEntity<PageResponse<PaymentResponse>> queue(@AuthenticationPrincipal UserPrincipal p, @RequestParam(defaultValue = "0") int page,
                                                               @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.queue(p, Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE)));
    }

    @GetMapping("/payments/verification-settings")
    public ResponseEntity<VerificationSettingsResponse> settings(@AuthenticationPrincipal UserPrincipal p) {
        return ResponseEntity.ok(settingsService.get(p));
    }

    @PutMapping("/payments/verification-settings")
    @Operation(summary = "Director sets (or clears) the threshold above which a payment needs verification")
    public ResponseEntity<VerificationSettingsResponse> updateSettings(@AuthenticationPrincipal UserPrincipal p, @RequestBody UpdateVerificationSettingsRequest body) {
        return ResponseEntity.ok(settingsService.update(p, body));
    }
}
