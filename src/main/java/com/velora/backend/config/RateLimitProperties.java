package com.velora.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Limits are per fixed window and enforced from shared PostgreSQL counters (see {@code RateLimitStore}).
 * <p>
 * Account-keyed limits use the normalised email whether or not the account exists, so a refusal never
 * reveals that an address is registered. Tiered login limits give progressive throttling: a short, strict
 * window per (IP, account) plus longer, looser ones, so a persistent attacker is slowed to a trickle while a
 * user who mistyped a password is held up for minutes, not locked out. Nothing here is a permanent lockout.
 */
@Configuration
@ConfigurationProperties(prefix = "app.rate-limit")
@Getter
@Setter
public class RateLimitProperties {

    private int forgotPasswordCapacity = 5;
    private Duration forgotPasswordDuration = Duration.ofMinutes(15);
    private int forgotPasswordEmailCapacity = 5;
    private Duration forgotPasswordEmailDuration = Duration.ofHours(1);

    private int mediaUploadCapacity = 20;
    private Duration mediaUploadDuration = Duration.ofHours(1);

    private int otpVerifyCapacity = 10;
    private Duration otpVerifyDuration = Duration.ofMinutes(1);
    private int otpVerifyAccountCapacity = 15;
    private Duration otpVerifyAccountDuration = Duration.ofMinutes(15);

    /** Failed password attempts for one account from one IP: strict short window, looser daily window. */
    private int loginAccountIpCapacity = 5;
    private Duration loginAccountIpDuration = Duration.ofMinutes(15);
    private int loginAccountIpDailyCapacity = 15;
    private Duration loginAccountIpDailyDuration = Duration.ofHours(24);
    /** Failed attempts from one IP across all accounts (credential stuffing). */
    private int loginIpCapacity = 40;
    private Duration loginIpDuration = Duration.ofMinutes(15);
    /**
     * Failed attempts on one account from ALL IPs. Deliberately high: it only stops a distributed attack and
     * every refusal is temporary, so an attacker cannot hold a real user out for longer than one window.
     */
    private int loginAccountCapacity = 30;
    private Duration loginAccountDuration = Duration.ofHours(1);

    private int registerIpCapacity = 10;
    private Duration registerIpDuration = Duration.ofHours(1);
    private int registerEmailCapacity = 3;
    private Duration registerEmailDuration = Duration.ofHours(1);

    private int resendVerificationIpCapacity = 10;
    private Duration resendVerificationIpDuration = Duration.ofMinutes(15);
    private int resendVerificationEmailCapacity = 5;
    private Duration resendVerificationEmailDuration = Duration.ofHours(1);

    /** How long a client that completed a sign-in stays "known" for an account (renewed at each sign-in). */
    private Duration knownClientTtl = Duration.ofDays(30);

    /** Login codes (OTP emails) that may be requested per account, after the password was proven. */
    private int loginOtpIssueCapacity = 6;
    private Duration loginOtpIssueDuration = Duration.ofHours(1);

    private int googleLoginIpCapacity = 30;

    private Duration googleLoginIpDuration = Duration.ofMinutes(15);
}
