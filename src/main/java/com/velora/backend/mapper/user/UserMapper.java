package com.velora.backend.mapper.user;

import com.velora.backend.entity.user.AdminSettings;
import com.velora.backend.dto.user.ProfessionalProfileResponse;
import com.velora.backend.dto.user.UserProfileResponse;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.user.User;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserProfileResponse toProfileResponse(User user, ProfessionalProfile professionalProfile) {
        return toProfileResponse(user, professionalProfile, null);
    }

    public UserProfileResponse toProfileResponse(User user, ProfessionalProfile professionalProfile,
                                                 AdminSettings adminSettings) {
        ProfessionalProfileResponse professionalResponse = professionalProfile == null ? null
                : new ProfessionalProfileResponse(
                        professionalProfile.getBio(),
                        professionalProfile.getYearsExperience(),
                        professionalProfile.getSpecialization(),
                        professionalProfile.getCity(),
                        professionalProfile.getAvailabilityStatus(),
                        professionalProfile.getAverageRating(),
                        professionalProfile.getRatingCount(),
                        professionalProfile.getApprovalStatus(),
                        professionalProfile.getApprovalNote()
                );

        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getAvatarUrl(),
                user.getRole(),
                user.getCreatedAt(),
                professionalResponse,
                user.getLastLoginAt(),
                user.getPasswordChangedAt(),
                adminSettings == null ? null : adminSettings.getAdminTitle(),
                adminSettings == null ? null : adminSettings.getLocation()
        );

    }
}
