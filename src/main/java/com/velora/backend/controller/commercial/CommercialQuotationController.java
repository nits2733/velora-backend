package com.velora.backend.controller.commercial;

import com.fasterxml.jackson.databind.JsonNode;
import com.velora.backend.dto.commercial.CommercialSettingsResponse;
import com.velora.backend.dto.commercial.UpdateCommercialLimitsRequest;
import com.velora.backend.dto.commercial.UpdatePaymentTermsRequest;
import com.velora.backend.dto.commercial.UpdateQuotationDocumentRequest;
import com.velora.backend.dto.quotation.ApprovalDecisionRequest;
import com.velora.backend.dto.quotation.CommercialQuotationResponse;
import com.velora.backend.dto.quotation.PendingApprovalResponse;
import com.velora.backend.dto.quotation.QuotationHistoryResponse;
import com.velora.backend.dto.quotation.QuotationWorkspaceResponse;
import com.velora.backend.dto.quotation.ReviseQuotationRequest;
import com.velora.backend.dto.quotation.SaveCommercialQuotationRequest;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.commercial.CommercialQuotationService;
import com.velora.backend.service.commercial.CommercialSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Admin-owned quotation authoring and the Director's approval. The role gate here is coarse (internal staff only);
 * the exact permission for each action is checked in the service, so it cannot be bypassed by another caller.
 */
@RestController
@RequestMapping("/api/commercial")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
@Tag(name = "Commercial quotations", description = "Costing, margin, discount, Director approval and dispatch (internal)")
public class CommercialQuotationController {

    private final CommercialQuotationService quotations;
    private final CommercialSettingsService settings;

    @GetMapping("/settings")
    @Operation(summary = "Commercial limits and quotation document details; null means not configured")
    public ResponseEntity<CommercialSettingsResponse> getSettings(@AuthenticationPrincipal UserPrincipal p) {
        return ResponseEntity.ok(settings.get(p));
    }

    @PutMapping("/settings/limits")
    @Operation(summary = "Set the maximum discount, minimum margin and self-approval policy (MANAGE_COMMERCIAL_LIMITS)")
    public ResponseEntity<CommercialSettingsResponse> updateLimits(@AuthenticationPrincipal UserPrincipal p,
                                                                   @Valid @RequestBody UpdateCommercialLimitsRequest r) {
        return ResponseEntity.ok(settings.updateLimits(p, r));
    }

    @PutMapping("/settings/payment-terms")
    @Operation(summary = "Set the standard payment terms (MANAGE_PAYMENT_TERMS)")
    public ResponseEntity<CommercialSettingsResponse> updatePaymentTerms(@AuthenticationPrincipal UserPrincipal p,
                                                                         @Valid @RequestBody UpdatePaymentTermsRequest r) {
        return ResponseEntity.ok(settings.updatePaymentTerms(p, r));
    }

    @PutMapping("/settings/document")
    @Operation(summary = "Company details, terms and tax statement printed on the quotation PDF (PREPARE_QUOTATIONS)")
    public ResponseEntity<CommercialSettingsResponse> updateDocument(@AuthenticationPrincipal UserPrincipal p,
                                                                     @Valid @RequestBody UpdateQuotationDocumentRequest r) {
        return ResponseEntity.ok(settings.updateDocument(p, r));
    }

    @GetMapping("/quotations/pending-approval")
    @Operation(summary = "Quotations waiting for a Director decision (APPROVE_COMMERCIAL_EXCEPTIONS)")
    public ResponseEntity<List<PendingApprovalResponse>> pending(@AuthenticationPrincipal UserPrincipal p) {
        return ResponseEntity.ok(quotations.pendingApprovals(p));
    }

    @GetMapping("/bookings/{bookingId}/workspace")
    @Operation(summary = "Request, site visits, estimate inputs and the quotation in one call")
    public ResponseEntity<QuotationWorkspaceResponse> workspace(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long bookingId) {
        return ResponseEntity.ok(quotations.workspace(p, bookingId));
    }

    @PutMapping("/bookings/{bookingId}/quotation")
    @Operation(summary = "Create or update the draft quotation for a request (PREPARE_QUOTATIONS)")
    public ResponseEntity<CommercialQuotationResponse> save(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long bookingId,
                                                            @Valid @RequestBody SaveCommercialQuotationRequest r) {
        return ResponseEntity.ok(quotations.saveDraft(p, bookingId, r));
    }

    @GetMapping("/quotations/{id}")
    @Operation(summary = "Internal view of a quotation: costing, margin, approval")
    public ResponseEntity<CommercialQuotationResponse> get(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(quotations.get(p, id));
    }

    @PostMapping("/quotations/{id}/submit")
    @Operation(summary = "Check the quotation against the commercial limits and, if an exception applies, ask for approval")
    public ResponseEntity<CommercialQuotationResponse> submit(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(quotations.submitForApproval(p, id));
    }

    @PostMapping("/quotations/{id}/decision")
    @Operation(summary = "Approve or reject a commercial exception (APPROVE_COMMERCIAL_EXCEPTIONS)")
    public ResponseEntity<CommercialQuotationResponse> decide(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                              @Valid @RequestBody ApprovalDecisionRequest r) {
        return ResponseEntity.ok(quotations.decide(p, id, r.approve(), r.comment()));
    }

    @PostMapping("/quotations/{id}/send")
    @Operation(summary = "Send the quotation to the customer. Refused while a needed approval is missing")
    public ResponseEntity<CommercialQuotationResponse> send(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(quotations.send(p, id));
    }

    @PostMapping("/quotations/{id}/revise")
    @Operation(summary = "Reopen a sent or rejected quotation as a new revision (an accepted one cannot be reopened)")
    public ResponseEntity<CommercialQuotationResponse> revise(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                              @Valid @RequestBody(required = false) ReviseQuotationRequest r) {
        return ResponseEntity.ok(quotations.revise(p, id, r == null ? null : r.reason()));
    }

    @GetMapping("/quotations/{id}/history")
    @Operation(summary = "Who did what, and the revisions that were sent")
    public ResponseEntity<QuotationHistoryResponse> history(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(quotations.history(p, id));
    }

    @GetMapping("/quotations/{id}/revisions/{revision}")
    @Operation(summary = "The frozen copy of a sent revision, including its internal costing")
    public ResponseEntity<JsonNode> revision(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @PathVariable int revision) {
        return ResponseEntity.ok(quotations.revision(p, id, revision));
    }

    @GetMapping("/quotations/{id}/pdf")
    @Operation(summary = "The customer-facing quotation as a PDF (drafts are watermarked)")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"QT-" + id + ".pdf\"")
                .body(quotations.pdf(p, id));
    }
}
