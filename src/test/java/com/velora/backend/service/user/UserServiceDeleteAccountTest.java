package com.velora.backend.service.user;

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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceDeleteAccountTest {

    @Mock private UserRepository userRepository;
    @Mock private ProfessionalProfileRepository professionalProfileRepository;
    @Mock private UserMapper userMapper;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private BookingRepository bookingRepository;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private DeviceTokenRepository deviceTokenRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private MoodboardItemRepository moodboardItemRepository;
    @Mock private VisionJobRepository visionJobRepository;
    @Mock private OtpRepository otpRepository;
    @InjectMocks private UserService service;

    private User user(Role role) {
        return User.builder()
                .id(7L)
                .email("real@person.com")
                .passwordHash("hash")
                .fullName("Real Person")
                .phone("+911234567890")
                .avatarUrl("https://img/a.png")
                .googleId("g-123")
                .authProvider(AuthProvider.GOOGLE)
                .emailVerified(true)
                .role(role)
                .build();
    }

    @Test
    void customerWithNoOpenRequests_isAnonymisedAndEveryPersonalRecordRemoved() {
        User customer = user(Role.CUSTOMER);
        when(userRepository.findById(7L)).thenReturn(Optional.of(customer));
        when(bookingRepository.existsByCustomerIdAndStatusIn(any(), anyCollection())).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("throwaway-hash");

        service.deleteAccount(7L);

        verify(refreshTokenService).revokeAllForUser(7L);
        verify(deviceTokenRepository).deleteByUserId(7L);
        verify(notificationRepository).deleteByRecipientId(7L);
        verify(moodboardItemRepository).deleteByUserId(7L);
        verify(visionJobRepository).deleteByUserId(7L);
        verify(otpRepository).deleteByEmail("real@person.com");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        User out = saved.getValue();
        assertThat(out.getEmail()).isEqualTo("deleted-7@deleted.invalid");
        assertThat(out.getFullName()).isEqualTo("Deleted user");
        assertThat(out.getPhone()).isNull();
        assertThat(out.getAvatarUrl()).isNull();
        assertThat(out.getGoogleId()).isNull();
        assertThat(out.isEmailVerified()).isFalse();
        assertThat(out.getPasswordHash()).isEqualTo("throwaway-hash");
    }

    @Test
    void customerWithAnOpenRequest_isRefusedAndNothingIsTouched() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(Role.CUSTOMER)));
        when(bookingRepository.existsByCustomerIdAndStatusIn(any(), anyCollection())).thenReturn(true);

        assertThatThrownBy(() -> service.deleteAccount(7L))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("open requests");

        verify(userRepository, never()).save(any());
        verify(refreshTokenService, never()).revokeAllForUser(any());
        verify(deviceTokenRepository, never()).deleteByUserId(any());
    }

    @Test
    void professionalWithAnOpenAssignment_isRefused() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(Role.PROFESSIONAL)));
        when(bookingRepository.existsByProfessionalIdAndStatusIn(any(), anyCollection())).thenReturn(true);

        assertThatThrownBy(() -> service.deleteAccount(7L))
                .isInstanceOf(InvalidStateTransitionException.class);

        verify(bookingRepository, never()).existsByCustomerIdAndStatusIn(any(), anyCollection());
    }

    @Test
    void professional_hasTheirProfileClearedAndIsMarkedUnavailable() {
        User pro = user(Role.PROFESSIONAL);
        ProfessionalProfile profile = ProfessionalProfile.builder()
                .user(pro).bio("bio").city("Pune").specialization("Painting")
                .availabilityStatus(AvailabilityStatus.AVAILABLE).build();
        when(userRepository.findById(7L)).thenReturn(Optional.of(pro));
        when(bookingRepository.existsByProfessionalIdAndStatusIn(any(), anyCollection())).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("x");
        when(professionalProfileRepository.findByUserId(7L)).thenReturn(Optional.of(profile));

        service.deleteAccount(7L);

        assertThat(profile.getBio()).isNull();
        assertThat(profile.getCity()).isNull();
        assertThat(profile.getSpecialization()).isNull();
        assertThat(profile.getAvailabilityStatus()).isEqualTo(AvailabilityStatus.UNAVAILABLE);
        verify(professionalProfileRepository).save(profile);
    }

    @Test
    void adminAccountsCannotBeDeletedThroughTheApp() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(Role.ADMIN)));

        assertThatThrownBy(() -> service.deleteAccount(7L)).isInstanceOf(UnauthorizedActionException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void unknownUser_isNotFound() {
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteAccount(7L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
