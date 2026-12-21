package com.velora.backend.dto.staff;

import com.velora.backend.entity.user.Permission;

/** One grantable permission, for the staff screen's checklist. */
public record PermissionOptionResponse(String code, String label, Permission.Group group, boolean directorLevel) {
}
