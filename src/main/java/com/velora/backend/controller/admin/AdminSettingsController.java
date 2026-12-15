package com.velora.backend.controller.admin;

import com.velora.backend.dto.settings.AuditLogResponse;
import com.velora.backend.dto.settings.ClientIpDiagnosticResponse;
import com.velora.backend.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;

import com.velora.backend.dto.settings.NotificationPreferencesResponse;
import com.velora.backend.dto.settings.SystemStatusResponse;
import com.velora.backend.dto.settings.UpdateNotificationPreferencesRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.settings.AdminSettingsService;
import com.velora.backend.service.settings.SystemStatusService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** The admin Settings page: notification preferences, system status and the audit log. Profile lives under /api/users/me. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin settings", description = "Preferences, system status and audit log for operations staff")
public class AdminSettingsController {

    private static final int MAX_PAGE_SIZE = 50;

    private final AdminSettingsService adminSettingsService;
    private final SystemStatusService systemStatusService;
    private final AuditLogService auditLogService;
    private final ClientIpResolver clientIpResolver;

    @GetMapping("/system/client-ip")
    @Operation(summary = "Deployment check: what this request looked like to the backend and which client IP the rate "
            + "limiter would key it on (peer address, forwarded headers, configured trust)")
    public ResponseEntity<ClientIpDiagnosticResponse> clientIp(HttpServletRequest request) {
        return ResponseEntity.ok(clientIpResolver.describe(request));
    }

    @GetMapping("/settings/preferences")
    @Operation(summary = "The signed-in admin's alert toggles (both default to on)")
    public ResponseEntity<NotificationPreferencesResponse> preferences(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(adminSettingsService.getPreferences(principal.getId()));
    }

    @PutMapping("/settings/preferences")
    @Operation(summary = "Change alert toggles; omitted fields keep their value")
    public ResponseEntity<NotificationPreferencesResponse> updatePreferences(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody UpdateNotificationPreferencesRequest request) {
        return ResponseEntity.ok(adminSettingsService.updatePreferences(principal.getId(), request));
    }

    @GetMapping("/system/status")
    @Operation(summary = "Live status of the API, database, media storage and push notifications")
    public ResponseEntity<SystemStatusResponse> systemStatus() {
        return ResponseEntity.ok(systemStatusService.status());
    }

    @GetMapping("/audit-log")
    @Operation(summary = "Admin actions, newest first. from/to are inclusive days in `zone` (default UTC)")
    public ResponseEntity<PageResponse<AuditLogResponse>> auditLog(
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return ResponseEntity.ok(auditLogService.list(action, actorId, from, to, zone, pageable));
    }

    @GetMapping("/audit-log/actions")
    @Operation(summary = "Every action code with its label, for the filter dropdown")
    public ResponseEntity<List<AuditLogResponse.ActionOption>> auditActions() {
        return ResponseEntity.ok(auditLogService.actions());
    }
}
