package com.velora.backend.service.user;

import com.velora.backend.dto.user.AdminCustomerResponse;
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
import com.velora.backend.repository.vision.VisionJobRepository;
import com.velora.backend.service.auth.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final ProfessionalProfileRepository professionalProfileRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final BookingRepository bookingRepository;
    private final RefreshTokenService refreshTokenService;
    private final DeviceTokenRepository deviceTokenRepository;
    private final NotificationRepository notificationRepository;
    private final MoodboardItemRepository moodboardItemRepository;
    private final VisionJobRepository visionJobRepository;
    private final OtpRepository otpRepository;

    /** Requests still in flight - deleting the account under them would strand the other party. */
    private static final List<BookingStatus> OPEN_STATUSES =
            List.of(BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING, BookingStatus.CONFIRMED);

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        User user = findUser(userId);
        ProfessionalProfile professionalProfile = user.getRole() == Role.PROFESSIONAL
                ? professionalProfileRepository.findByUserId(userId).orElse(null)
                : null;
        return userMapper.toProfileResponse(user, professionalProfile);
    }

    /**
     * Contact details for operations staff. Only customers are served here, and anyone else is reported
     * as not found - same message as a missing id - so this cannot be used to probe which ids are
     * professionals or admins.
     */
    @Transactional(readOnly = true)
    public AdminCustomerResponse getCustomerForAdmin(Long customerId) {
        User user = userRepository.findById(customerId)
                .filter(candidate -> candidate.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));
        return toAdminCustomer(user);
    }

    /**
     * The same details for many customers in one call, so a table of bookings needs one request instead
     * of one per row. Ids that are unknown or not customers are silently left out (the caller matches
     * rows by id), and the result follows the order of {@code customerIds}.
     */
    @Transactional(readOnly = true)
    public List<AdminCustomerResponse> getCustomersForAdmin(List<Long> customerIds) {
        Map<Long, User> byId = new HashMap<>();
        userRepository.findAllById(new LinkedHashSet<>(customerIds)).stream()
                .filter(user -> user.getRole() == Role.CUSTOMER)
                .forEach(user -> byId.put(user.getId(), user));
        return new LinkedHashSet<>(customerIds).stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .map(this::toAdminCustomer)
                .toList();
    }

    private AdminCustomerResponse toAdminCustomer(User user) {
        return new AdminCustomerResponse(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
                user.isEmailVerified(), user.getCreatedAt(), bookingRepository.countByCustomerId(user.getId()));
    }

    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findUser(userId);

        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.phone() != null) {
            user.setPhone(request.phone());
        }
        if (request.avatarUrl() != null) {
            user.setAvatarUrl(request.avatarUrl());
        }
        userRepository.save(user);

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

        return userMapper.toProfileResponse(user, professionalProfile);
    }

    /**
     * Account deletion required by the app stores. The row is anonymised rather than removed:
     * bookings, quotations and reviews reference the user, and the other party's history must
     * survive. Everything personal goes - identity, sessions, devices, notifications, moodboards,
     * AI-studio jobs. The email becomes an unreachable placeholder and the password a throwaway,
     * so the account can never sign in again and the real address is free to re-register.
     */
    @Transactional
    public void deleteAccount(Long userId) {
        User user = findUser(userId);

        if (user.getRole() == Role.ADMIN) {
            throw new UnauthorizedActionException("Admin accounts cannot be deleted from the app");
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
        visionJobRepository.deleteByUserId(userId);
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
