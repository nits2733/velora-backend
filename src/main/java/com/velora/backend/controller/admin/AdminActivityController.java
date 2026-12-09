package com.velora.backend.controller.admin;

import com.velora.backend.dto.booking.AdminActivityResponse;
import com.velora.backend.service.booking.AdminOverviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/activity")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin activity", description = "Recent happenings across all bookings, for the dashboard feed")
public class AdminActivityController {

    private final AdminOverviewService adminOverviewService;

    @GetMapping
    @Operation(summary = "The most recent booking events across the platform, newest first (default 20, at most 50). "
            + "Built from the booking timeline (admin only)")
    public ResponseEntity<List<AdminActivityResponse>> recent(@RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok(adminOverviewService.recentActivity(limit));
    }
}
