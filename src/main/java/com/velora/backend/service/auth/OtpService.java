package com.velora.backend.service.auth;

import com.velora.backend.config.OtpProperties;
import com.velora.backend.entity.auth.Otp;
import com.velora.backend.entity.auth.OtpPurpose;
import com.velora.backend.exception.InvalidOtpException;
import com.velora.backend.exception.MaxOtpAttemptsException;
import com.velora.backend.exception.OtpExpiredException;
import com.velora.backend.exception.ResendCooldownException;
import com.velora.backend.repository.auth.OtpRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class OtpService {

    private final OtpRepository otpRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final OtpProperties otpProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * {@code noRollbackFor} the cooldown: it is thrown before anything is written, and the unauthenticated
     * callers (forgot password, resend) swallow it to answer the same as for an unknown address - which must
     * not leave their transaction marked rollback-only.
     */
    @Transactional(noRollbackFor = ResendCooldownException.class)
    public String generateAndSendOtp(String email, OtpPurpose purpose) {

        String normalizedEmail = email.trim().toLowerCase();
        Instant now = Instant.now();

        // 1. Resend cooldown check
        Optional<Otp> existingOtp = otpRepository.findTopByEmailAndPurposeOrderByCreatedAtDesc(normalizedEmail, purpose);
        if (existingOtp.isPresent() && existingOtp.get().getCreatedAt() != null) {
            Instant cooldownThreshold = existingOtp.get().getCreatedAt().plusSeconds(otpProperties.getCooldownSeconds());
            if (cooldownThreshold.isAfter(now)) {
                throw new ResendCooldownException("Please wait " + otpProperties.getCooldownSeconds() + " seconds before requesting another OTP");
            }
        }

        // 2. Generate 6-digit OTP using SecureRandom
        String rawOtp = String.valueOf(100000 + secureRandom.nextInt(900000));

        // 3. Delete previous OTP records for same email + purpose
        otpRepository.deleteByEmailAndPurpose(normalizedEmail, purpose);

        // 4. Save new OTP with BCrypt hash
        Otp otpEntity = Otp.builder()
                .email(normalizedEmail)
                .otpHash(passwordEncoder.encode(rawOtp))
                .purpose(purpose)
                .attemptCount(0)
                .expiresAt(now.plus(Duration.ofMinutes(otpProperties.getExpiryMinutes())))
                .createdAt(now)
                .build();

        otpRepository.save(otpEntity);

        // 5. Send raw OTP via email service
        emailService.sendOtpEmail(normalizedEmail, rawOtp, purpose);

        return rawOtp;
    }

    /**
     * {@code noRollbackFor}: a wrong guess, an expired code and an exhausted code all signal failure by
     * throwing, and a rollback would undo the very attempt count / deletion this method just made - leaving
     * an attacker unlimited guesses. Callers that wrap this in their own transaction must list the same
     * exceptions (see {@code AuthService}); {@code OtpAttemptPersistenceIT} guards every entry point.
     */
    @Transactional(noRollbackFor = {InvalidOtpException.class, OtpExpiredException.class, MaxOtpAttemptsException.class})
    public boolean verifyOtp(String email, String rawOtp, OtpPurpose purpose) {
        String normalizedEmail = email.trim().toLowerCase();
        Instant now = Instant.now();

        Otp savedOtp = otpRepository.findTopByEmailAndPurposeOrderByCreatedAtDesc(normalizedEmail, purpose)
                .orElseThrow(() -> new InvalidOtpException("Invalid OTP"));

        // Check expiration
        if (savedOtp.isExpired(now)) {
            otpRepository.deleteOtpById(savedOtp.getId());
            throw new OtpExpiredException("OTP has expired. Request a new one");
        }

        // Spend one guess BEFORE comparing, as one conditional UPDATE: concurrent guesses are serialised on
        // the row, so no more than maxAttempts of them ever reach the comparison.
        if (otpRepository.tryConsumeAttempt(savedOtp.getId(), otpProperties.getMaxAttempts()) == 0) {
            otpRepository.deleteOtpById(savedOtp.getId());
            throw new MaxOtpAttemptsException("Too many failed attempts. Please request a new OTP");
        }

        if (!passwordEncoder.matches(rawOtp, savedOtp.getOtpHash())) {
            throw new InvalidOtpException("Invalid OTP");
        }

        // Single use: if a concurrent request already consumed this OTP, this one is just another failure.
        if (otpRepository.deleteOtpById(savedOtp.getId()) == 0) {
            throw new InvalidOtpException("Invalid OTP");
        }
        return true;

    }
}
