package com.velora.backend.service.auth;

import com.velora.backend.dto.auth.LoginRequest;
import com.velora.backend.dto.auth.OtpResponse;
import com.velora.backend.entity.auth.OtpPurpose;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.JwtService;
import com.velora.backend.service.notification.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceAdminLoginTest {

    @Mock private UserRepository userRepository;
    @Mock private ProfessionalProfileRepository professionalProfileRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private OtpService otpService;
    @Mock private GoogleTokenVerifier googleTokenVerifier;
    @Mock private NotificationService notificationService;
    @Mock private com.velora.backend.service.common.RateLimiterService rateLimiterService;
    @InjectMocks private AuthService authService;

    private User user(Role role) {
        return User.builder().id(1L).email("admin@velora.com").fullName("Admin").role(role).emailVerified(true).build();
    }

    @Test
    void anAdminWithTheRightPasswordIsSentALoginOtp() {
        when(userRepository.findByEmail("admin@velora.com")).thenReturn(Optional.of(user(Role.ADMIN)));

        OtpResponse response = authService.adminLogin(new LoginRequest("  Admin@Velora.com ", "Admin@123"));

        assertThat(response.requiresOtp()).isTrue();
        verify(authenticationManager).authenticate(any());
        verify(otpService).generateAndSendOtp("admin@velora.com", OtpPurpose.LOGIN);
    }

    @Test
    void aCustomerWithTheRightPasswordGetsTheSameErrorAsAWrongPasswordAndNoOtp() {
        when(userRepository.findByEmail("cust@velora.com")).thenReturn(Optional.of(user(Role.CUSTOMER)));

        assertThatThrownBy(() -> authService.adminLogin(new LoginRequest("cust@velora.com", "Password@1")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid email or password");

        verifyNoInteractions(otpService);
    }

    @Test
    void aProfessionalIsTurnedAwayToo() {
        when(userRepository.findByEmail("pro@velora.com")).thenReturn(Optional.of(user(Role.PROFESSIONAL)));

        assertThatThrownBy(() -> authService.adminLogin(new LoginRequest("pro@velora.com", "Password@1")))
                .isInstanceOf(BadCredentialsException.class);

        verifyNoInteractions(otpService);
    }

    @Test
    void aWrongPasswordIsRejectedByTheAuthenticationManagerBeforeAnythingElse() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.adminLogin(new LoginRequest("admin@velora.com", "nope")))
                .isInstanceOf(BadCredentialsException.class);

        verifyNoInteractions(userRepository, otpService);
    }

    @Test
    void aSuspendedStaffAccountGetsNoLoginOtp() {
        User suspended = user(Role.STAFF);
        suspended.setAccountStatus(com.velora.backend.entity.user.AccountStatus.SUSPENDED);
        when(userRepository.findByEmail("admin@velora.com")).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> authService.adminLogin(new LoginRequest("admin@velora.com", "Staff@12345")))
                .isInstanceOf(com.velora.backend.exception.AuthenticationFailedException.class);

        verifyNoInteractions(otpService);
    }
}
