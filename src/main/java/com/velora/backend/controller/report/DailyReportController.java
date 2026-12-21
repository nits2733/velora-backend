package com.velora.backend.controller.report;

import com.velora.backend.dto.report.CustomerUpdateResponse;
import com.velora.backend.dto.report.DailyReportListItem;
import com.velora.backend.dto.report.DailyReportResponse;
import com.velora.backend.dto.report.ReviewNoteRequest;
import com.velora.backend.dto.report.SaveCustomerUpdateRequest;
import com.velora.backend.dto.report.SaveDailyReportRequest;
import com.velora.backend.dto.report.WorkerRequest;
import com.velora.backend.dto.report.WorkerResponse;
import com.velora.backend.entity.report.ReportStatus;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.report.CustomerUpdateService;
import com.velora.backend.service.report.DailyReportService;
import com.velora.backend.service.report.WorkerService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.RestController;

/** Workers, internal daily reports, review, and the customer updates Admin publishes. Staff only. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
@Tag(name = "Daily reports", description = "Workforce records, supervisor daily reports, Admin review and customer updates")
public class DailyReportController {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_WORKER_PAGE = 200;

    private final WorkerService workers;
    private final DailyReportService reports;
    private final CustomerUpdateService updates;

    private static Pageable pageable(int page, int size, int max) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), max));
    }

    // ---- workers

    @GetMapping("/workers")
    @Operation(summary = "Worker records. Supervisors receive active workers only")
    public ResponseEntity<PageResponse<WorkerResponse>> workers(@AuthenticationPrincipal UserPrincipal p, @RequestParam(defaultValue = "false") boolean activeOnly,
                                                                @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        return ResponseEntity.ok(workers.list(p, activeOnly, pageable(page, size, MAX_WORKER_PAGE)));
    }

    @PostMapping("/workers")
    public ResponseEntity<WorkerResponse> addWorker(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody WorkerRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workers.create(p, body));
    }

    @PutMapping("/workers/{id}")
    public ResponseEntity<WorkerResponse> editWorker(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @Valid @RequestBody WorkerRequest body) {
        return ResponseEntity.ok(workers.update(p, id, body));
    }

    @PostMapping("/workers/{id}/deactivate")
    public ResponseEntity<WorkerResponse> deactivate(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(workers.setActive(p, id, false));
    }

    @PostMapping("/workers/{id}/activate")
    public ResponseEntity<WorkerResponse> activate(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(workers.setActive(p, id, true));
    }

    // ---- reports

    @GetMapping("/daily-reports")
    @Operation(summary = "Review queue across projects (reviewers)")
    public ResponseEntity<PageResponse<DailyReportListItem>> queue(@AuthenticationPrincipal UserPrincipal p, @RequestParam(required = false) ReportStatus status,
                                                                   @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(reports.queue(p, status, pageable(page, size, MAX_PAGE_SIZE)));
    }

    @GetMapping("/daily-reports/{id}")
    public ResponseEntity<DailyReportResponse> report(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(reports.get(p, id));
    }

    @GetMapping("/projects/{projectId}/daily-reports")
    public ResponseEntity<PageResponse<DailyReportListItem>> projectReports(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId,
                                                                            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(reports.listForProject(p, projectId, pageable(page, size, MAX_PAGE_SIZE)));
    }

    @PostMapping("/projects/{projectId}/daily-reports")
    @Operation(summary = "File the day's report (any actively assigned supervisor). 409 if that date already has one")
    public ResponseEntity<DailyReportResponse> file(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId, @Valid @RequestBody SaveDailyReportRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reports.create(p, projectId, body));
    }

    @PutMapping("/daily-reports/{id}")
    @Operation(summary = "Edit a submitted report or answer a correction request. Approved reports are locked")
    public ResponseEntity<DailyReportResponse> edit(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @Valid @RequestBody SaveDailyReportRequest body) {
        return ResponseEntity.ok(reports.update(p, id, body));
    }

    @PostMapping("/daily-reports/{id}/approve")
    public ResponseEntity<DailyReportResponse> approve(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(reports.approve(p, id));
    }

    @PostMapping("/daily-reports/{id}/request-correction")
    public ResponseEntity<DailyReportResponse> correction(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @Valid @RequestBody ReviewNoteRequest body) {
        return ResponseEntity.ok(reports.requestCorrection(p, id, body.note()));
    }

    // ---- customer updates

    @GetMapping("/projects/{projectId}/customer-updates")
    public ResponseEntity<PageResponse<CustomerUpdateResponse>> projectUpdates(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId,
                                                                               @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(updates.listForProject(p, projectId, pageable(page, size, MAX_PAGE_SIZE)));
    }

    @PostMapping("/projects/{projectId}/customer-updates")
    @Operation(summary = "Draft a customer update from an approved report")
    public ResponseEntity<CustomerUpdateResponse> draft(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId, @Valid @RequestBody SaveCustomerUpdateRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(updates.create(p, projectId, body));
    }

    @PutMapping("/customer-updates/{id}")
    public ResponseEntity<CustomerUpdateResponse> editUpdate(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @Valid @RequestBody SaveCustomerUpdateRequest body) {
        return ResponseEntity.ok(updates.update(p, id, body));
    }

    @PostMapping("/customer-updates/{id}/publish")
    public ResponseEntity<CustomerUpdateResponse> publish(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(updates.publish(p, id));
    }

    @PostMapping("/customer-updates/{id}/withdraw")
    public ResponseEntity<CustomerUpdateResponse> withdraw(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(updates.withdraw(p, id));
    }
}
