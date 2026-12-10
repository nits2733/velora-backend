package com.velora.backend.controller.admin;

import com.velora.backend.dto.report.DemandHeatmapResponse;
import com.velora.backend.dto.report.ProfessionalLeaderboardResponse;
import com.velora.backend.dto.report.QuotationFunnelResponse;
import com.velora.backend.dto.report.ReportBreakdownsResponse;
import com.velora.backend.dto.report.ReportOverviewResponse;
import com.velora.backend.dto.report.ReportTrendResponse;
import com.velora.backend.dto.report.UrgentReportResponse;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.service.report.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Reports &amp; Analytics. Common params: {@code from}/{@code to} (inclusive {@code yyyy-MM-dd}, both or neither,
 * default last 30 days, at most 366 days), {@code zone} (default UTC) and the optional filters {@code categoryId}
 * (a top-level category includes its sub-categories), {@code city} ("Unknown" = no city) and {@code requestType}.
 */
@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin reports", description = "Read-only analytics for operations staff")
public class AdminReportController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ReportService reportService;

    @GetMapping("/overview")
    @Operation(summary = "KPI cards (repeat rate, quotation acceptance, average quotation value, median time to assign) "
            + "each with the previous period, the request funnel and the time-to-assign distribution")
    public ResponseEntity<ReportOverviewResponse> overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) RequestType requestType) {
        return ResponseEntity.ok(reportService.overview(from, to, zone, categoryId, city, requestType));
    }

    @GetMapping("/breakdowns")
    @Operation(summary = "Requests by category (sub-categories rolled up), city and type, plus cancellation reasons. "
            + "limit (default 6, max 20) caps the category and city lists; the rest is one 'Other' row")
    public ResponseEntity<ReportBreakdownsResponse> breakdowns(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) RequestType requestType,
            @RequestParam(required = false) Integer limit) {
        return ResponseEntity.ok(reportService.breakdowns(from, to, zone, categoryId, city, requestType, limit));
    }

    @GetMapping("/professionals")
    @Operation(summary = "Leaderboard of approved professionals: rating, jobs completed/assigned in the window, completion "
            + "rate, declines. sortBy = rating (default) | completionRate | jobsCompleted. totalActiveProfessionals ignores filters")
    public ResponseEntity<ProfessionalLeaderboardResponse> professionals(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "rating") String sortBy,
            @RequestParam(defaultValue = "desc") String direction,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(reportService.professionals(from, to, zone, categoryId, city, sortBy,
                "asc".equalsIgnoreCase(direction), Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE)));
    }

    @GetMapping("/trend")
    @Operation(summary = "Requests created / completed / cancelled and quoted value per day (per week beyond 60 days)")
    public ResponseEntity<ReportTrendResponse> trend(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) RequestType requestType) {
        return ResponseEntity.ok(reportService.trend(from, to, zone, categoryId, city, requestType));
    }

    @GetMapping("/demand-heatmap")
    @Operation(summary = "Requests created by weekday (Monday first) x hour of day in zone")
    public ResponseEntity<DemandHeatmapResponse> demandHeatmap(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) RequestType requestType) {
        return ResponseEntity.ok(reportService.demandHeatmap(from, to, zone, categoryId, city, requestType));
    }

    @GetMapping("/quotation-funnel")
    @Operation(summary = "Quotations sent in the window: viewed, accepted, rejected, expired, still waiting, and the median hours to a decision")
    public ResponseEntity<QuotationFunnelResponse> quotationFunnel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) RequestType requestType) {
        return ResponseEntity.ok(reportService.quotationFunnel(from, to, zone, categoryId, city, requestType));
    }

    @GetMapping("/urgent")
    @Operation(summary = "Share of requests flagged urgent, and the median time to first assignment for urgent vs normal ones")
    public ResponseEntity<UrgentReportResponse> urgent(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) RequestType requestType) {
        return ResponseEntity.ok(reportService.urgent(from, to, zone, categoryId, city, requestType));
    }
}
