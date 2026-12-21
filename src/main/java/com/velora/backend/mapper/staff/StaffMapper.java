package com.velora.backend.mapper.staff;

import com.velora.backend.dto.staff.PermissionOptionResponse;
import com.velora.backend.dto.staff.StaffResponse;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.security.UserPrincipal;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
public class StaffMapper {

    public StaffResponse toResponse(User user) {
        // Batch-loaded lazily inside the caller's transaction; UserPrincipal ignores a set that is not loaded.
        org.hibernate.Hibernate.initialize(user.getPermissions());
        // Same rule the request chain uses, so the screen shows exactly what the account can do.
        List<Permission> effective = UserPrincipal.fromEntity(user).getPermissions().stream().sorted().toList();
        return new StaffResponse(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(), user.getRole(),
                user.getRole() == Role.ADMIN, user.getAccountStatus(), effective, user.getLastLoginAt(),
                user.getCreatedAt());
    }

    public List<PermissionOptionResponse> permissionCatalogue() {
        return Arrays.stream(Permission.values())
                .map(p -> new PermissionOptionResponse(p.name(), p.getLabel(), p.getGroup(), p.isDirectorLevel()))
                .toList();
    }
}
