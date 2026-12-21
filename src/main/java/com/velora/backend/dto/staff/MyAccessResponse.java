package com.velora.backend.dto.staff;

import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;

import java.util.List;

/** What the signed-in internal user may do, so the dashboard can show only the matching screens. */
public record MyAccessResponse(Long userId, Role role, List<Permission> permissions) {
}
