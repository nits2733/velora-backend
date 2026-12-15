package com.velora.backend.controller.auth;

import com.velora.backend.exception.ResendCooldownException;
import com.velora.backend.security.ClientIpResolver;

import org.springframework.security.authentication.BadCredentialsException;
import com.velora.backend.dto.auth.AuthResponse;
import com.velora.backend.dto.auth.ChangePasswordRequest;
import com.velora.backend.dto.auth.ForgotPasswordRequest;
import com.velora.backend.dto.auth.ForgotPasswordResponse;
import com.velora.backend.dto.auth.GoogleLoginRequest;
import com.velora.backend.dto.auth.LoginRequest;
import com.velora.backend.dto.auth.MessageResponse;
import com.velora.backend.dto.auth.OtpResponse;
import com.velora.backend.dto.auth.RefreshTokenRequest;
import com.velora.backend.dto.auth.RegisterRequest;
import com.velora.backend.dto.auth.ResetPasswordRequest;
import com.velora.backend.dto.auth.ResetTokenResponse;
import com.velora.backend.dto.auth.VerifyOtpRequest;
import com.velora.backend.dto.auth.VerifyResetOtpRequest;
import com.velora.backend.entity.auth.OtpPurpose;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.auth.AuthService;
import com.velora.backend.service.auth.OtpService;
import com.velora.backend.service.auth.PasswordService;
import com.velora.backend.service.common.RateLimiterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Registration, 2FA OTP login, sessions and password management")
public class AuthController {

    private final AuthService authService;
    private final OtpService otpService;
    private final PasswordService passwordService;
    private final UserRepository userRepository;
    private final RateLimiterService rateLimiterService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/register")
    @Operation(summary = "Register a new customer or professional account and dispatch an email verification OTP")
    public ResponseEntity<OtpResponse> register(@Valid @RequestBody RegisterRequest request,
                                                HttpServletRequest httpRequest) {
        rateLimiterService.checkRegister(clientIpResolver.resolve(httpRequest), request.email());
        OtpResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Verify the registration OTP and receive JWT access token + refresh token")
    public ResponseEntity<AuthResponse> verifyEmail(@Valid @RequestBody VerifyOtpRequest request,
                                                     HttpServletRequest httpRequest) {
        rateLimiterService.checkOtpVerify(clientIpResolver.resolve(httpRequest), request.email());
        return ResponseEntity.ok(authService.verifyEmail(request));
    }

    @PostMapping("/resend-verification-otp")
    @Operation(summary = "Resend the email verification OTP (always returns success to prevent enumeration)")
    public ResponseEntity<MessageResponse> resendVerificationOtp(@Valid @RequestBody ForgotPasswordRequest request,
                                                                  HttpServletRequest httpRequest) {
        rateLimiterService.checkResendVerification(clientIpResolver.resolve(httpRequest), request.email());
        authService.resendVerificationOtp(request.email());
        return ResponseEntity.ok(new MessageResponse("If this email is registered and unverified, an OTP has been sent"));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate credentials and dispatch 2FA login OTP")
    public ResponseEntity<OtpResponse> login(@Valid @RequestBody LoginRequest request,
                                             HttpServletRequest httpRequest) {
        return ResponseEntity.ok(guardedLogin(request, httpRequest, authService::login));
    }

    @PostMapping("/admin/login")
    @Operation(summary = "Admin dashboard login step 1: like /login, but refuses non-admin accounts before any "
            + "OTP is sent. Step 2 is the shared /verify-login-otp")
    public ResponseEntity<OtpResponse> adminLogin(@Valid @RequestBody LoginRequest request,
                                                  HttpServletRequest httpRequest) {
        return ResponseEntity.ok(guardedLogin(request, httpRequest, authService::adminLogin));
    }

    @PostMapping("/verify-login-otp")
    @Operation(summary = "Verify login OTP and receive JWT access token + refresh token")
    public ResponseEntity<AuthResponse> verifyLoginOtp(@Valid @RequestBody VerifyOtpRequest request,
                                                       HttpServletRequest httpRequest) {
        String clientIp = clientIpResolver.resolve(httpRequest);
        rateLimiterService.checkOtpVerify(clientIp, request.email());
        AuthResponse response = authService.verifyLoginOtp(request);
        rateLimiterService.markKnownClient(clientIp, request.email());
        return ResponseEntity.ok(response);

    }

    @PostMapping("/google")
    @Operation(summary = "Sign in or register with a Google ID token (customer accounts only)")
    public ResponseEntity<AuthResponse> google(@Valid @RequestBody GoogleLoginRequest request,
                                               HttpServletRequest httpRequest) {
        rateLimiterService.checkGoogleLogin(clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok(authService.googleLogin(request));
    }

    @PostMapping({"/forgot-password", "/password/forgot"})
    @Operation(summary = "Request password reset OTP (always returns success to prevent enumeration)")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request,
                                                                  HttpServletRequest httpRequest) {
        // Limited before the existence check and on the address alone, so a refusal says nothing about the account.
        rateLimiterService.checkForgotPassword(clientIpResolver.resolve(httpRequest), request.email());

        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            try {
                otpService.generateAndSendOtp(normalizedEmail, OtpPurpose.PASSWORD_RESET);
            } catch (ResendCooldownException stillCoolingDown) {
                // A code was sent moments ago. Answer exactly as for an unknown address: a 429 here would
                // tell the caller this email is registered.
            }
        }

        return ResponseEntity.ok(new ForgotPasswordResponse("If this email is registered, an OTP has been sent"));
    }

    @PostMapping("/verify-reset-otp")
    @Operation(summary = "Verify password reset OTP and obtain a single-use reset token")
    public ResponseEntity<ResetTokenResponse> verifyResetOtp(@Valid @RequestBody VerifyResetOtpRequest request,
                                                             HttpServletRequest httpRequest) {
        rateLimiterService.checkOtpVerify(clientIpResolver.resolve(httpRequest), request.email());
        String normalizedEmail = request.email().trim().toLowerCase();

        otpService.verifyOtp(normalizedEmail, request.otp(), OtpPurpose.PASSWORD_RESET);
        String rawResetToken = passwordService.createResetToken(normalizedEmail);

        return ResponseEntity.ok(new ResetTokenResponse(rawResetToken));
    }

    @PostMapping({"/reset-password", "/password/reset"})
    @Operation(summary = "Reset password using single-use reset token and new password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordService.resetPassword(request.effectiveToken(), request.newPassword());
        return ResponseEntity.ok(new MessageResponse("Password reset successful. Please log in."));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Exchange a refresh token for a new access + refresh token pair")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    @Operation(summary = "End this session (idempotent - an unknown token is still a success)")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    @Operation(summary = "End every session for the current user (requires a valid access token)")
    public ResponseEntity<Void> logoutEverywhere(@AuthenticationPrincipal UserPrincipal principal) {
        authService.logoutEverywhere(principal.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password/change")
    @Operation(summary = "Change your own password (requires current password; revokes all sessions)")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal UserPrincipal principal,
                                               @Valid @RequestBody ChangePasswordRequest request) {
        passwordService.changePassword(principal.getId(), request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    /**
     * Runs a password-login step under the login limits. A slot is taken before the password is checked and
     * handed back unless the password was wrong, so only failed guesses count against the caller.
     */
    private OtpResponse guardedLogin(LoginRequest request, HttpServletRequest httpRequest,
                                     java.util.function.Function<LoginRequest, OtpResponse> step) {
        RateLimiterService.Permit permit =
                rateLimiterService.acquireLogin(clientIpResolver.resolve(httpRequest), request.email());
        try {
            OtpResponse response = step.apply(request);
            permit.release();
            return response;
        } catch (BadCredentialsException wrongPassword) {
            throw wrongPassword; // a failed guess stays counted
        } catch (RuntimeException other) {
            permit.release(); // password was right (unverified, suspended, OTP cooldown, ...) - not a guess
            throw other;
        }
    }

}
