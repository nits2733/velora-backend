package com.velora.backend.dto.staff;

import com.velora.backend.entity.user.Permission;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

/** The full set of permissions the staff member should have after the change (an empty set removes them all). */
public record UpdateStaffPermissionsRequest(@NotNull Set<Permission> permissions) {
}
