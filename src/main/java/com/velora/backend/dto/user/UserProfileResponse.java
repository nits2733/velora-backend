package com.velora.backend.dto.user;

import com.velora.backend.entity.user.Role;

import java.time.Instant;

public record UserProfileResponse(
        Long id,
        String email,
        String fullName,
        String phone,
        String avatarUrl,
        Role role,
        Instant createdAt,
        ProfessionalProfileResponse professionalProfile,
        /** Last real sign-in (password, OTP or Google; not a token refresh). Null until the first one after this field shipped. */
        Instant lastLoginAt,
        /** Null if the password was never changed since the field shipped. */
        Instant passwordChangedAt,
        /** ADMIN only: display-only job title shown on the Settings page. */
        String adminTitle,
        /** ADMIN only: display-only location shown on the Settings page. */
        String location
) {
    public UserProfileResponse(Long id, String email, String fullName, String phone, String avatarUrl, Role role,
                               Instant createdAt, ProfessionalProfileResponse professionalProfile) {
        this(id, email, fullName, phone, avatarUrl, role, createdAt, professionalProfile, null, null, null, null);
    }
}

