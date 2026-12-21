package com.velora.backend.dto.staff;

import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;

import java.time.Instant;
import java.util.List;

/**
 * One internal account. {@code permissions} lists the permissions actually in force, which for the legacy ADMIN
 * account (not editable here) is the implicit set it holds.
 */
public record StaffResponse(
        Long id,
        String email,
        String fullName,
        String phone,
        Role role,
        boolean legacyAdmin,
        AccountStatus status,
        List<Permission> permissions,
        Instant lastLoginAt,
        Instant createdAt
) {
}
