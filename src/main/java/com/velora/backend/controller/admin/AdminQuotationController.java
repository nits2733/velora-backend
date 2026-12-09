package com.velora.backend.controller.admin;

import com.velora.backend.dto.quotation.AdminQuotationFilter;
import com.velora.backend.dto.quotation.AdminQuotationResponse;
import com.velora.backend.dto.quotation.AdminQuotationStatsResponse;
import com.velora.backend.dto.quotation.QuotationDisplayStatus;
import com.velora.backend.service.quotation.AdminQuotationService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/quotations")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin quotations", description = "Every quotation across the platform, for operations staff")
public class AdminQuotationController {

    private static final int MAX_PAGE_SIZE = 50;

    private final AdminQuotationService adminQuotationService;

    @GetMapping
    @Operation(summary = "Paged list of every quotation with both people and the booking context (admin only). "
            + "status is the display status (SENT excludes expired; EXPIRED = sent and past its valid-until). "
            + "unanswered=true keeps SENT quotations waiting at least unansweredDays (default 3). search matches "
            + "'QT-884', 'GRV-2034', a bare id, or a customer/professional name")
    public ResponseEntity<PageResponse<AdminQuotationResponse>> list(
            @RequestParam(required = false) QuotationDisplayStatus status,
            @RequestParam(defaultValue = "false") boolean unanswered,
            @RequestParam(required = false) Integer unansweredDays,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long professionalId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long bookingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @Parameter(description = "createdAt (default), totalAmount, validUntil, sentAt or unansweredFirst")
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminQuotationFilter filter = new AdminQuotationFilter(status, unanswered, unansweredDays, search,
                professionalId, customerId, bookingId, from, to, zone, sortBy, "asc".equalsIgnoreCase(direction));
        return ResponseEntity.ok(adminQuotationService.list(
                filter, Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE)));
    }

    @GetMapping("/stats")
    @Operation(summary = "Headline numbers and per-status counts. from and to (created dates, both or neither) "
            + "set the window; without them the figures cover all time and there is no previous-period rate (admin only)")
    public ResponseEntity<AdminQuotationStatsResponse> stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) Integer unansweredDays) {
        return ResponseEntity.ok(adminQuotationService.stats(zone, from, to, unansweredDays));
    }

    @GetMapping("/{id}")
    @Operation(summary = "One quotation with its line items, rejection reason, timeline times and the "
            + "professional's rating and specialization (admin only)")
    public ResponseEntity<AdminQuotationResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(adminQuotationService.get(id));
    }

    @PostMapping("/{id}/reminder")
    @Operation(summary = "Send the customer a follow-up reminder about a quotation they have not answered. "
            + "409 unless it is SENT; 429 if one was already sent in the last 24 hours (admin only)")
    public ResponseEntity<AdminQuotationResponse> sendReminder(@PathVariable Long id) {
        return ResponseEntity.ok(adminQuotationService.sendReminder(id));
    }
}
