package com.velora.backend.controller.admin;

import com.velora.backend.dto.booking.AdminSummaryResponse;
import com.velora.backend.dto.booking.DailyRequestStats;
import com.velora.backend.service.booking.AdminOverviewService;
import com.velora.backend.service.booking.BookingStatsService;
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
import java.util.List;

@RestController
@RequestMapping("/api/admin/stats")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin stats", description = "Aggregates for the admin dashboard charts")
public class AdminStatsController {

    private final BookingStatsService bookingStatsService;
    private final AdminOverviewService adminOverviewService;

    @GetMapping("/summary")
    @Operation(summary = "Headline numbers: average time from request to first assignment over the last 30 days, "
            + "and the platform-wide average rating (admin only). Either is null when there is no data yet")
    public ResponseEntity<AdminSummaryResponse> summary() {
        return ResponseEntity.ok(adminOverviewService.summary());
    }

    @GetMapping("/requests-by-day")
    @Operation(summary = "Requests created, completed and cancelled per day for from..to inclusive (yyyy-MM-dd, "
            + "at most 180 days), one row per day. Days are cut in the optional IANA zone, default UTC (admin only)")
    public ResponseEntity<List<DailyRequestStats>> requestsByDay(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone) {
        return ResponseEntity.ok(bookingStatsService.requestsByDay(from, to, zone));
    }
}
