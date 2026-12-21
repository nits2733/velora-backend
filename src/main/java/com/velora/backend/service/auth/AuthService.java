package com.velora.backend.service.auth;

import java.time.Instant;
import com.velora.backend.aspect.Audited;
import com.velora.backend.entity.audit.AuditAction;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.velora.backend.dto.auth.AuthResponse;
import com.velora.backend.dto.auth.GoogleLoginRequest;
import com.velora.backend.dto.auth.LoginRequest;
import com.velora.backend.dto.auth.OtpResponse;
import com.velora.backend.dto.auth.RegisterRequest;
import com.velora.backend.dto.auth.VerifyOtpRequest;
import com.velora.backend.entity.auth.OtpPurpose;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.AuthProvider;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.AuthenticationFailedException;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidOtpException;
import com.velora.backend.exception.MaxOtpAttemptsException;
import com.velora.backend.exception.OtpExpiredException;
import com.velora.backend.exception.ResendCooldownException;

import com.velora.backend.exception.UserNotFoundException;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.JwtService;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.common.RateLimiterService;
import com.velora.backend.service.notification.NotificationService;

import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final ProfessionalProfileRepository professionalProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final RefreshTokenService refreshTokenService;
    private final OtpService otpService;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final NotificationService notificationService;
    private final RateLimiterService rateLimiterService;


    /**
     * Creates the account but withholds tokens until the email is verified via OTP -
     * otherwise anyone could register with someone else's address and get a working
     * session for it.
     */
    @Transactional
    public OtpResponse register(RegisterRequest request) {
        if (request.role() == Role.ADMIN || request.role() == Role.STAFF) {
            throw new IllegalArgumentException("Cannot self-register as an admin or staff account");
        }

        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName().trim())
                .phone(request.phone())
                .role(request.role())
                .emailVerified(false)
                .build();

        user = userRepository.save(user);

        if (user.getRole() == Role.PROFESSIONAL) {
            // A new professional is invisible to assignment until an admin approves them.
            ProfessionalProfile profile = ProfessionalProfile.builder()
                    .user(user)
                    .approvalStatus(ProfessionalApprovalStatus.PENDING)
                    .build();
            professionalProfileRepository.save(profile);
            for (User admin : userRepository.findByRole(Role.ADMIN)) {
                notificationService.create(admin, NotificationType.PROFESSIONAL_SIGNUP,
                        "New professional awaiting approval",
                        user.getFullName() + " signed up as a professional.", null);
            }
        }

        otpService.generateAndSendOtp(normalizedEmail, OtpPurpose.EMAIL_VERIFY);
        return new OtpResponse("Verification OTP sent to your email", true);
    }

    /**
     * Verifies the registration OTP, activates the account and issues its first session.
     */
    @Transactional(noRollbackFor = {InvalidOtpException.class, OtpExpiredException.class, MaxOtpAttemptsException.class})
    public AuthResponse verifyEmail(VerifyOtpRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        otpService.verifyOtp(normalizedEmail, request.otp(), OtpPurpose.EMAIL_VERIFY);

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UserNotFoundException("Invalid email or OTP"));

        user.setEmailVerified(true);
        userRepository.save(user);

        return issueSession(user);
    }

    /** Always succeeds outwardly, even for an unknown or already-verified email, to avoid account enumeration. */
    @Transactional
    public void resendVerificationOtp(String email) {
        String normalizedEmail = email.trim().toLowerCase();

        userRepository.findByEmail(normalizedEmail)
                .filter(user -> !user.isEmailVerified())
                .ifPresent(user -> {
                    try {
                        otpService.generateAndSendOtp(normalizedEmail, OtpPurpose.EMAIL_VERIFY);
                    } catch (ResendCooldownException stillCoolingDown) {
                        // A code was sent moments ago. Answer exactly as for an unknown address: a 429 here
                        // would tell the caller this email is registered and unverified.
                    }
                });
    }

    /**
     * Authenticates email and password, then triggers 2FA email OTP.
     */
    public OtpResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password()));

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UserNotFoundException("Invalid email or password"));

        if (!user.isEmailVerified()) {
            throw new AuthenticationFailedException(
                    "Email not verified. Check your inbox for the verification OTP, or request a new one");
        }
        requireNotSuspended(user);

        rateLimiterService.checkLoginOtpIssue(normalizedEmail);
        otpService.generateAndSendOtp(normalizedEmail, OtpPurpose.LOGIN);
        return new OtpResponse("OTP sent to your email", true);
    }

    /**
     * Said plainly because the caller has already proven the password, so there is nothing left to hide. The
     * login endpoints check it before sending an OTP, and every session (OTP, Google, refresh) is issued
     * through {@link #issueSession}, which checks it again.
     */
    private void requireNotSuspended(User user) {
        if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
            throw new AuthenticationFailedException("Your account has been suspended. Please contact Velora support");
        }
    }

    /**
     * Same as {@link #login} for the admin dashboard, but a non-admin is turned away before any OTP is
     * sent: otherwise a customer who wandered onto the admin site would get a real login code emailed,
     * and (with the right code) a valid session. The refusal reuses the wrong-password error, so this
     * endpoint cannot be used to learn which accounts are admins.
     */
    public OtpResponse adminLogin(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password()));

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UserNotFoundException("Invalid email or password"));

        if (user.getRole() != Role.ADMIN && user.getRole() != Role.STAFF) {
            throw new BadCredentialsException("Invalid email or password");
        }
        // Same as the customer login: no code is emailed to a suspended account.
        requireNotSuspended(user);

        rateLimiterService.checkLoginOtpIssue(normalizedEmail);
        otpService.generateAndSendOtp(normalizedEmail, OtpPurpose.LOGIN);
        return new OtpResponse("OTP sent to your email", true);
    }

    /**
     * Verifies login OTP and issues access token + refresh token session.
     */
    @Transactional(noRollbackFor = {InvalidOtpException.class, OtpExpiredException.class, MaxOtpAttemptsException.class})
    public AuthResponse verifyLoginOtp(VerifyOtpRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        otpService.verifyOtp(normalizedEmail, request.otp(), OtpPurpose.LOGIN);

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UserNotFoundException("Invalid email or password"));

        return issueSession(user);
    }

    /**
     * Signs in with a Google ID token - customer accounts only. A first-time email
     * creates a new customer (already email-verified, since Google vouched for it); a
     * returning email on an existing LOCAL account gets linked (Google has proven
     * ownership of that address) rather than rejected as a duplicate.
     */
    @Transactional
    public AuthResponse googleLogin(GoogleLoginRequest request) {
        GoogleIdToken.Payload payload = googleTokenVerifier.verify(request.idToken());
        String normalizedEmail = payload.getEmail().trim().toLowerCase();

        User user = userRepository.findByGoogleId(payload.getSubject())
                .or(() -> userRepository.findByEmail(normalizedEmail))
                .orElseGet(() -> createGoogleCustomer(normalizedEmail, payload));

        if (user.getRole() != Role.CUSTOMER) {
            throw new AuthenticationFailedException("Google Sign-In is only available for customer accounts");
        }

        if (user.getGoogleId() == null) {
            if (!user.isEmailVerified()) {
                // A password-registered account whose e-mail was never verified may have been created by someone
                // else (pre-registration). Google has now proven who owns the address, so drop the old password
                // and any sessions it opened.
                user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
                user.setPasswordChangedAt(java.time.Instant.now());
                user.setEmailVerified(true);
                refreshTokenService.revokeAllForUser(user.getId());
            }
            user.setGoogleId(payload.getSubject());
            userRepository.save(user);
        }

        return issueSession(user);
    }

    private User createGoogleCustomer(String email, GoogleIdToken.Payload payload) {
        Object name = payload.get("name");
        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
                .fullName(name != null ? name.toString() : email)
                .avatarUrl((String) payload.get("picture"))
                .role(Role.CUSTOMER)
                .emailVerified(true)
                .authProvider(AuthProvider.GOOGLE)
                .googleId(payload.getSubject())
                .build();

        return userRepository.save(user);
    }

    /**
     * Trades a refresh token for a new pair.
     */
    @Transactional
    public AuthResponse refresh(String refreshToken) {
        User user = refreshTokenService.consumeAndRotate(refreshToken);
        return issueTokens(user);
    }

    /** Ends one session. */
    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    /** Ends every session for this user. */
    @Transactional
    @Audited(action = AuditAction.SESSIONS_REVOKED, targetType = "USER", targetIdArg = 0, summary = "Signed out of all devices")
    public void logoutEverywhere(Long userId) {
        refreshTokenService.revokeAllForUser(userId);
    }

    /** A real sign-in (password, OTP, Google): stamps the last-login time, then issues tokens. */
    private AuthResponse issueSession(User user) {
        requireNotSuspended(user);
        user.setLastLoginAt(Instant.now());
        return issueTokens(user);
    }

    /** Token pair only - also used by refresh, which is not a sign-in. */
    private AuthResponse issueTokens(User user) {
        requireNotSuspended(user);

        String accessToken = jwtService.generateToken(UserPrincipal.fromEntity(user));
        String refreshToken = refreshTokenService.issue(user);

        return AuthResponse.of(accessToken, refreshToken,
                user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }
}
