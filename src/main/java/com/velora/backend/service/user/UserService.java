package com.velora.backend.service.user;

import com.velora.backend.aspect.Audited;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.user.AdminSettings;
import com.velora.backend.repository.user.AdminSettingsRepository;
import java.time.Instant;
import com.velora.backend.dto.user.UpdateProfileRequest;
import com.velora.backend.dto.user.UserProfileResponse;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.professional.AvailabilityStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.user.AuthProvider;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.user.UserMapper;
import com.velora.backend.repository.auth.OtpRepository;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.moodboard.MoodboardItemRepository;
import com.velora.backend.repository.notification.DeviceTokenRepository;
import com.velora.backend.repository.notification.NotificationRepository;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.auth.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final com.velora.backend.service.media.ImageUrlPolicy imageUrlPolicy;

    private final UserRepository userRepository;
    private final ProfessionalProfileRepository professionalProfileRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final BookingRepository bookingRepository;
    private final RefreshTokenService refreshTokenService;
    private final DeviceTokenRepository deviceTokenRepository;
    private final NotificationRepository notificationRepository;
    private final MoodboardItemRepository moodboardItemRepository;
    private final OtpRepository otpRepository;
    private final AdminSettingsRepository adminSettingsRepository;

    /** Requests still in flight - deleting the account under them would strand the other party. */
    private static final List<BookingStatus> OPEN_STATUSES =
            List.of(BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING, BookingStatus.CONFIRMED);

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        User user = findUser(userId);
        ProfessionalProfile professionalProfile = user.getRole() == Role.PROFESSIONAL
                ? professionalProfileRepository.findByUserId(userId).orElse(null)
                : null;
        return userMapper.toProfileResponse(user, professionalProfile, adminSettingsFor(user));
    }

    private AdminSettings adminSettingsFor(User user) {
        return user.getRole() == Role.ADMIN ? adminSettingsRepository.findById(user.getId()).orElse(null) : null;
    }

    @Transactional
    @Audited(action = AuditAction.PROFILE_UPDATED, targetType = "USER", targetIdArg = 0, summary = "Updated their profile")
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findUser(userId);

        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.phone() != null) {
            user.setPhone(request.phone());
        }
        if (request.avatarUrl() != null) {
            if (!request.avatarUrl().equals(user.getAvatarUrl())) {
                imageUrlPolicy.requireOwnImage(request.avatarUrl(), "avatarUrl");
            }
            user.setAvatarUrl(request.avatarUrl());
        }
        userRepository.save(user);

        AdminSettings adminSettings = null;
        if (user.getRole() == Role.ADMIN) {
            adminSettings = adminSettingsRepository.findById(userId)
                    .orElseGet(() -> AdminSettings.builder().userId(userId).build());
            if (request.adminTitle() != null) {
                adminSettings.setAdminTitle(request.adminTitle().isBlank() ? null : request.adminTitle().trim());
            }
            if (request.location() != null) {
                adminSettings.setLocation(request.location().isBlank() ? null : request.location().trim());
            }
            adminSettings.setUpdatedAt(Instant.now());
            adminSettings = adminSettingsRepository.save(adminSettings);
        }

        ProfessionalProfile professionalProfile = null;
        if (user.getRole() == Role.PROFESSIONAL) {
            professionalProfile = professionalProfileRepository.findByUserId(userId)
                    .orElseGet(() -> ProfessionalProfile.builder().user(user).build());

            if (request.bio() != null) {
                professionalProfile.setBio(request.bio());
            }
            if (request.yearsExperience() != null) {
                professionalProfile.setYearsExperience(request.yearsExperience());
            }
            if (request.specialization() != null) {
                professionalProfile.setSpecialization(request.specialization());
            }
            if (request.city() != null) {
                professionalProfile.setCity(request.city());
            }
            if (request.availabilityStatus() != null) {
                professionalProfile.setAvailabilityStatus(request.availabilityStatus());
            }
            professionalProfile = professionalProfileRepository.save(professionalProfile);
        }

        return userMapper.toProfileResponse(user, professionalProfile, adminSettings);
    }

    /**
     * Account deletion
 required by the app stores. The row is anonymised rather than removed:
     * bookings, quotations and reviews reference the user, and the other party's history must
     * survive. Everything personal goes - identity, sessions, devices, notifications, moodboards,
     * AI-studio jobs. The email becomes an unreachable placeholder and the password a throwaway,
     * so the account can never sign in again and the real address is free to re-register.
     */
    @Transactional
    public void deleteAccount(Long userId) {
        User user = findUser(userId);

        if (user.getRole() == Role.ADMIN || user.getRole() == Role.STAFF) {
            throw new UnauthorizedActionException("Admin and staff accounts cannot be deleted from the app");
        }
        boolean hasOpenBookings = user.getRole() == Role.PROFESSIONAL
                ? bookingRepository.existsByProfessionalIdAndStatusIn(userId, OPEN_STATUSES)
                : bookingRepository.existsByCustomerIdAndStatusIn(userId, OPEN_STATUSES);
        if (hasOpenBookings) {
            throw new InvalidStateTransitionException(
                    "You still have open requests. Cancel or complete them before deleting your account");
        }

        String originalEmail = user.getEmail();
        refreshTokenService.revokeAllForUser(userId);
        deviceTokenRepository.deleteByUserId(userId);
        notificationRepository.deleteByRecipientId(userId);
        moodboardItemRepository.deleteByUserId(userId);
        otpRepository.deleteByEmail(originalEmail);

        user.setEmail("deleted-" + userId + "@deleted.invalid");
        user.setFullName("Deleted user");
        user.setPhone(null);
        user.setAvatarUrl(null);
        user.setGoogleId(null);
        user.setAuthProvider(AuthProvider.LOCAL);
        user.setEmailVerified(false);
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        userRepository.save(user);

        if (user.getRole() == Role.PROFESSIONAL) {
            professionalProfileRepository.findByUserId(userId).ifPresent(profile -> {
                profile.setBio(null);
                profile.setCity(null);
                profile.setSpecialization(null);
                profile.setAvailabilityStatus(AvailabilityStatus.UNAVAILABLE);
                professionalProfileRepository.save(profile);
            });
        }
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }
}
