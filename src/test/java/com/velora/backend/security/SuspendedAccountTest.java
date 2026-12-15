package com.velora.backend.security;

import com.velora.backend.config.JwtProperties;
import com.velora.backend.dto.auth.LoginRequest;
import com.velora.backend.dto.auth.VerifyOtpRequest;
import com.velora.backend.entity.auth.OtpPurpose;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.AuthenticationFailedException;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.auth.AuthService;
import com.velora.backend.service.auth.GoogleTokenVerifier;
import com.velora.backend.service.auth.OtpService;
import com.velora.backend.service.auth.RefreshTokenService;
import com.velora.backend.service.notification.NotificationService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** A suspended account is shut out at every door: login, the OTP step, refresh, and any token it already holds. */
@ExtendWith(MockitoExtension.class)
class SuspendedAccountTest {

    private static final String MESSAGE = "Your account has been suspended. Please contact Velora support";

    @Mock private UserRepository userRepository;
    @Mock private ProfessionalProfileRepository professionalProfileRepository;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private OtpService otpService;
    @Mock private GoogleTokenVerifier googleTokenVerifier;
    @Mock private NotificationService notificationService;
    @Mock private com.velora.backend.service.common.RateLimiterService rateLimiterService;

    private JwtService jwtService;
    private AuthService authService;

    private final User suspended = User.builder().id(5L).email("sam@velora.test").fullName("Sam")
            .role(Role.CUSTOMER).emailVerified(true).accountStatus(AccountStatus.SUSPENDED).build();

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("test-secret-key-at-least-32-bytes-long!!");
        properties.setExpirationMs(1000 * 60 * 60);
        properties.setIssuer("velora-test");
        jwtService = new JwtService(properties);
        authService = new AuthService(userRepository, professionalProfileRepository, new BCryptPasswordEncoder(),
                jwtService, authenticationManager, refreshTokenService, otpService, googleTokenVerifier,
                notificationService, rateLimiterService);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void loginWithTheRightPasswordIsToldPlainlyAndNoOtpIsSent() {
        when(userRepository.findByEmail("sam@velora.test")).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> authService.login(new LoginRequest("sam@velora.test", "Password@1")))
                .isInstanceOf(AuthenticationFailedException.class).hasMessage(MESSAGE);

        verify(authenticationManager).authenticate(any());
        verifyNoInteractions(otpService);
    }

    @Test
    void anOtpThatWasIssuedBeforeTheSuspensionCannotBeRedeemedForASession() {
        when(userRepository.findByEmail("sam@velora.test")).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> authService.verifyLoginOtp(new VerifyOtpRequest("sam@velora.test", "123456")))
                .isInstanceOf(AuthenticationFailedException.class).hasMessage(MESSAGE);

        verify(otpService).verifyOtp("sam@velora.test", "123456", OtpPurpose.LOGIN);
        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void aRefreshTokenHeldBeforeTheSuspensionBuysNothing() {
        when(refreshTokenService.consumeAndRotate("old-refresh")).thenReturn(suspended);

        assertThatThrownBy(() -> authService.refresh("old-refresh"))
                .isInstanceOf(AuthenticationFailedException.class).hasMessage(MESSAGE);

        verify(refreshTokenService).consumeAndRotate("old-refresh");
        org.mockito.Mockito.verifyNoMoreInteractions(refreshTokenService);
    }

    @Test
    void anAccessTokenAlreadyInHandStopsWorkingAtOnce() throws Exception {
        String token = jwtService.generateToken(UserPrincipal.fromEntity(suspended));
        UserDetailsService details = mock(UserDetailsService.class);
        when(details.loadUserByUsername("sam@velora.test")).thenReturn(UserPrincipal.fromEntity(suspended));
        JwtAuthFilter filter = new JwtAuthFilter(jwtService, details);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/bookings");
        request.addHeader("Authorization", "Bearer " + token);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain).doFilter(any(), any());
    }

    @Test
    void anActiveAccountsTokenStillAuthenticates() throws Exception {
        User active = User.builder().id(6L).email("ok@velora.test").fullName("Ok").role(Role.CUSTOMER).build();
        String token = jwtService.generateToken(UserPrincipal.fromEntity(active));
        UserDetailsService details = mock(UserDetailsService.class);
        when(details.loadUserByUsername("ok@velora.test")).thenReturn(UserPrincipal.fromEntity(active));
        JwtAuthFilter filter = new JwtAuthFilter(jwtService, details);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/bookings");
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, new MockHttpServletResponse(), mock(FilterChain.class));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("ok@velora.test");
    }

    @Test
    void thePrincipalReportsSuspensionButStaysEnabledSoTheProviderCannotLeakIt() {
        UserPrincipal principal = UserPrincipal.fromEntity(suspended);

        assertThat(principal.isSuspended()).isTrue();
        assertThat(principal.isEnabled()).isTrue();
        assertThat(principal.isAccountNonLocked()).isTrue();
        assertThat(UserPrincipal.fromEntity(User.builder().id(1L).email("a@b.c").role(Role.CUSTOMER).build()).isSuspended())
                .isFalse();
    }
}
