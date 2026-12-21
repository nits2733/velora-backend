package com.velora.backend.service.common;

import com.velora.backend.config.RateLimitProperties;
import com.velora.backend.exception.RateLimitExceededException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * Abuse limits for the sensitive and expensive endpoints. All counters live in PostgreSQL
 * ({@link RateLimitStore}), so they are atomic, shared by every backend instance and survive restarts.
 * <p>
 * Every refusal is the same {@link RateLimitExceededException} (HTTP 429 + Retry-After) whether or not the
 * account involved exists. Account identifiers are hashed before they are stored, so the counter table holds
 * no email addresses.
 */
@Service
@Slf4j
public class RateLimiterService {

    private final RateLimitProperties props;
    private final RateLimitStore store;
    private final Clock clock;

    @Autowired
    public RateLimiterService(RateLimitProperties props, RateLimitStore store) {
        this(props, store, Clock.systemUTC());
    }

    RateLimiterService(RateLimitProperties props, RateLimitStore store, Clock clock) {
        this.props = props;
        this.store = store;
        this.clock = clock;
    }

    /**
     * One limit: {@code capacity} per {@code window} for the (scope, id) pair, waived while the marker row named by
     * {@code unlessMarkedKey} (if any) is live.
     */
    public record Limit(String scope, String id, int capacity, Duration window, String unlessMarkedKey) {
        public Limit(String scope, String id, int capacity, Duration window) {
            this(scope, id, capacity, window, null);
        }
    }

    /** The slots a request took; {@link #release()} hands them back (idempotent). */
    public final class Permit {
        private final List<String> keys;
        private boolean released;

        private Permit(List<String> keys) {
            this.keys = keys;
        }

        public synchronized void release() {
            if (released) {
                return;
            }
            released = true;
            store.release(keys);
        }
    }

    // ---- endpoint limits ---------------------------------------------------------------------------------

    /**
     * Password login (customer and admin). A slot is taken BEFORE the password is checked - so a burst of
     * parallel guesses cannot all slip through - and handed back by {@link Permit#release()} unless the
     * password was wrong, so only failed guesses end up counted.
     */
    public Permit acquireLogin(String clientIp, String email) {
        String account = accountId(email);
        return acquire("Too many sign-in attempts. Please wait a while before trying again.",
                new Limit("login-ip", clientIp, props.getLoginIpCapacity(), props.getLoginIpDuration()),
                new Limit("login-acct-ip", account + "|" + clientIp, props.getLoginAccountIpCapacity(), props.getLoginAccountIpDuration()),
                new Limit("login-acct-ip-day", account + "|" + clientIp, props.getLoginAccountIpDailyCapacity(), props.getLoginAccountIpDailyDuration()),
                // The all-IPs account ceiling exists to stop a distributed attack, so it is waived for a client
                // that has completed a sign-in to this account before: a user on a device/network they have
                // signed in from is not held out by strangers' failures. The strict per-(account, IP) limits
                // above still apply to that client.
                new Limit("login-acct", account, props.getLoginAccountCapacity(), props.getLoginAccountDuration(),
                        knownClientKey(account, clientIp)));
    }


    /** Called after a COMPLETED sign-in (password and OTP): this client becomes a known one for this account. */
    public void markKnownClient(String clientIp, String email) {
        store.mark(knownClientKey(accountId(email), clientIp), clock.instant().plus(props.getKnownClientTtl()));
    }

    /**
     * Cap on login codes sent per account. Applied only after the password was proven, so a refusal reveals
     * nothing; it bounds how many fresh OTPs (and so how many 5-guess batches) a password holder can request.
     */
    public void checkLoginOtpIssue(String email) {
        acquire("Too many verification codes were requested. Please wait before trying again.",
                new Limit("login-otp-issue", accountId(email), props.getLoginOtpIssueCapacity(), props.getLoginOtpIssueDuration()));
    }

    private static String knownClientKey(String account, String clientIp) {
        return "known:" + account + "|" + clientIp;
    }


    public void checkRegister(String clientIp, String email) {
        acquire("Too many sign-up attempts. Please wait before trying again.",
                new Limit("register-ip", clientIp, props.getRegisterIpCapacity(), props.getRegisterIpDuration()),
                new Limit("register-email", accountId(email), props.getRegisterEmailCapacity(), props.getRegisterEmailDuration()));
    }

    public void checkResendVerification(String clientIp, String email) {
        acquire("Too many verification requests. Please wait before trying again.",
                new Limit("resend-ip", clientIp, props.getResendVerificationIpCapacity(), props.getResendVerificationIpDuration()),
                new Limit("resend-email", accountId(email), props.getResendVerificationEmailCapacity(), props.getResendVerificationEmailDuration()));
    }

    public void checkForgotPassword(String clientIp, String email) {
        acquire("Too many password reset requests. Please wait a few minutes before trying again.",
                new Limit("forgot-ip", clientIp, props.getForgotPasswordCapacity(), props.getForgotPasswordDuration()),
                new Limit("forgot-email", accountId(email), props.getForgotPasswordEmailCapacity(), props.getForgotPasswordEmailDuration()));
    }

    /**
     * Every OTP check (sign-up, login, password reset). On top of this, each OTP itself accepts only a
     * few guesses - see {@code OtpService}.
     */
    public void checkOtpVerify(String clientIp, String email) {
        acquire("Too many verification attempts. Please wait a minute before trying again.",
                new Limit("otp-ip", clientIp, props.getOtpVerifyCapacity(), props.getOtpVerifyDuration()),
                new Limit("otp-acct-ip", accountId(email) + "|" + clientIp, props.getOtpVerifyAccountCapacity(), props.getOtpVerifyAccountDuration()));
    }

    public void checkGoogleLogin(String clientIp) {
        acquire("Too many sign-in attempts. Please wait before trying again.",
                new Limit("google-ip", clientIp, props.getGoogleLoginIpCapacity(), props.getGoogleLoginIpDuration()));
    }

    /** Media uploads: per signed-in user, or per IP when there is no user. */
    public void checkMediaUploadRateLimit(String clientIdentifier) {
        acquire("Upload limit exceeded. Please wait before uploading more files.",
                new Limit("media-upload", clientIdentifier, props.getMediaUploadCapacity(), props.getMediaUploadDuration()));
    }

    // ---- engine ------------------------------------------------------------------------------------------

    /**
     * Takes one slot from every limit, or none - in a single database transaction, so a refusal by any limit
     * leaves every counter untouched. The refusal carries the wait until the refusing window ends.
     */
    public Permit acquire(String refusalMessage, Limit... limits) {
        Instant now = clock.instant();
        List<RateLimitCounterOps.Spec> specs = new ArrayList<>();
        for (Limit limit : limits) {
            long windowSeconds = Math.max(1, limit.window().toSeconds());
            long index = Math.floorDiv(now.getEpochSecond(), windowSeconds);
            Instant windowEnd = Instant.ofEpochSecond((index + 1) * windowSeconds);
            String key = limit.scope() + ":" + limit.id() + ":" + windowSeconds + ":" + index;
            specs.add(new RateLimitCounterOps.Spec(key, limit.capacity(), windowEnd, limit.unlessMarkedKey()));
        }
        RateLimitStore.Result result = store.tryConsumeAll(specs, now);
        if (!result.admitted()) {
            long retryAfter = Math.max(1, result.refusedBy().windowEnd().getEpochSecond() - now.getEpochSecond());
            throw new RateLimitExceededException(refusalMessage, retryAfter);
        }
        return new Permit(result.taken());
    }


    /** Normalised and hashed, so the same address always maps to one key and none is stored in the clear. */
    static String accountId(String email) {
        String normalised = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(normalised.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required but unavailable", e);
        }
    }

    /** Expired windows are never read again; every instance sweeping them is harmless. */
    @Scheduled(fixedRate = 600_000)
    public void deleteExpiredCounters() {
        int removed = store.deleteExpired(clock.instant());
        if (removed > 0) {
            log.debug("Deleted {} expired rate-limit counters", removed);
        }
    }
}
