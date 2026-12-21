package com.velora.backend.dto.staff;

import com.velora.backend.entity.user.Permission;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * Creates a staff account. No password is supplied: the person sets their own through the normal
 * "forgot password" email code, so nobody ever handles another person's password.
 */
public record CreateStaffRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 150) String fullName,
        @Size(max = 30) String phone,
        Set<Permission> permissions
) {
}
