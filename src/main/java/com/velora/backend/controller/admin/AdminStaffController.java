package com.velora.backend.controller.admin;

import com.velora.backend.dto.staff.CreateStaffRequest;
import com.velora.backend.dto.staff.MyAccessResponse;
import com.velora.backend.dto.staff.PermissionOptionResponse;
import com.velora.backend.dto.staff.StaffResponse;
import com.velora.backend.dto.staff.UpdateStaffPermissionsRequest;
import com.velora.backend.dto.staff.UpdateStaffStatusRequest;
import com.velora.backend.mapper.staff.StaffMapper;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.staff.StaffService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

import java.util.List;

/** Staff accounts and the duties (permissions) each holds. */
@RestController
@RequestMapping("/api/admin/staff")
@RequiredArgsConstructor
@Tag(name = "Staff and permissions", description = "Internal staff accounts and the permissions that govern them")
public class AdminStaffController {

    private static final int MAX_PAGE_SIZE = 50;

    private final StaffService staffService;
    private final StaffMapper staffMapper;

    @GetMapping("/me/access")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    @Operation(summary = "The signed-in internal user's role and effective permissions")
    public ResponseEntity<MyAccessResponse> myAccess(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(staffService.myAccess(principal.getId()));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('PERM_MANAGE_STAFF')")
    @Operation(summary = "Every grantable permission, grouped, with the director-level ones marked")
    public ResponseEntity<List<PermissionOptionResponse>> permissions() {
        return ResponseEntity.ok(staffMapper.permissionCatalogue());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PERM_MANAGE_STAFF')")
    @Operation(summary = "Internal accounts (staff and the legacy admin), with their effective permissions")
    public ResponseEntity<PageResponse<StaffResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return ResponseEntity.ok(staffService.list(
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by("fullName").ascending())));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PERM_MANAGE_STAFF')")
    @Operation(summary = "Create a staff account. The person sets their own password with 'forgot password'")
    public ResponseEntity<StaffResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                @Valid @RequestBody CreateStaffRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(staffService.create(principal.getId(), request));
    }

    @PutMapping("/{id}/permissions")
    @PreAuthorize("hasAuthority('PERM_MANAGE_STAFF')")
    @Operation(summary = "Replace a staff member's permissions. Director-level ones need the right to grant them")
    public ResponseEntity<StaffResponse> updatePermissions(@AuthenticationPrincipal UserPrincipal principal,
                                                           @PathVariable Long id,
                                                           @Valid @RequestBody UpdateStaffPermissionsRequest request) {
        return ResponseEntity.ok(staffService.updatePermissions(principal.getId(), id, request.permissions()));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('PERM_MANAGE_STAFF')")
    @Operation(summary = "Suspend or reinstate a staff account")
    public ResponseEntity<StaffResponse> updateStatus(@AuthenticationPrincipal UserPrincipal principal,
                                                      @PathVariable Long id,
                                                      @Valid @RequestBody UpdateStaffStatusRequest request) {
        return ResponseEntity.ok(staffService.updateStatus(principal.getId(), id, request.status()));
    }
}
