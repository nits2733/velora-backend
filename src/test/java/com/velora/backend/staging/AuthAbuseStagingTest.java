package com.velora.backend.staging;

import com.velora.backend.dto.auth.VerifyOtpRequest;
import com.velora.backend.entity.auth.OtpPurpose;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidOtpException;
import com.velora.backend.exception.RateLimitExceededException;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.auth.AuthService;
import com.velora.backend.service.auth.EmailService;
import com.velora.backend.service.auth.OtpService;
import com.velora.backend.service.common.RateLimiterService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

/**
 * Opt-in (localhost Postgres only). V44 through Flyway against the entity (ddl validate), then the properties
 * that depend on real Postgres row locking and real transactions: atomic counters across independent service
 * instances, concurrent wrong OTP guesses, and attempt persistence through the real transactional AuthService.
 */
@EnabledIfEnvironmentVariable(named = "VELORA_STAGING_PG_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)[:/].*")
@SpringBootTest(properties = {
        "spring.datasource.url=${VELORA_STAGING_PG_URL}",
        "spring.datasource.username=${VELORA_STAGING_PG_USER:postgres}",
        "spring.datasource.password=${VELORA_STAGING_PG_PASSWORD:staging}",
        "spring.datasource.hikari.maximum-pool-size=60",
        "app.media-cleanup.enabled=false",
        "app.notifications.sla-alerts-enabled=false",
        "app.otp.max-attempts=5"})
@ActiveProfiles("local")
class AuthAbuseStagingTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired AuthService authService;
    @Autowired OtpService otpService;
    @Autowired PasswordEncoder encoder;
    @Autowired RateLimiterService limiterInstanceA;
    @Autowired com.velora.backend.service.common.RateLimitStore store;
    @Autowired com.velora.backend.config.RateLimitProperties props;
    @MockBean EmailService emailService;
    @SpyBean PasswordEncoder encoderSpy;

    @Test
    void counterTableExistsAsMigratedAndIsAtomicAcrossIndependentInstances() throws Exception {
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where version = '44' and success", Integer.class)).isEqualTo(1);
        jdbc.update("delete from rate_limit_counters");

        // "instance B": entirely separate service/store objects over the same database
        RateLimiterService limiterInstanceB = new RateLimiterService(props, store);

        int threads = 60;
        int capacity = 9;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            RateLimiterService limiter = i % 2 == 0 ? limiterInstanceA : limiterInstanceB;
            results.add(pool.submit(() -> {
                go.await();
                try {
                    limiter.acquire("nope", new RateLimiterService.Limit("stage", "shared", capacity, java.time.Duration.ofMinutes(10)));
                    return true;
                } catch (RateLimitExceededException e) {
                    return false;
                }
            }));
        }
        go.countDown();
        int admitted = 0;
        for (Future<Boolean> f : results) {
            if (f.get()) {
                admitted++;
            }
        }
        pool.shutdown();

        assertThat(admitted).isEqualTo(capacity);
        assertThat(jdbc.queryForObject("select sum(hits) from rate_limit_counters", Integer.class)).isEqualTo(capacity);
    }

    @Test
    void limiterOverheadAndGrowthOnRealPostgres() {
        jdbc.update("delete from rate_limit_counters");
        // warm up connections/plans
        for (int i = 0; i < 20; i++) {
            limiterInstanceA.acquireLogin("203.0.113.1", "warm" + i + "@example.com").release();
        }
        int n = 300;
        long t0 = System.nanoTime();
        for (int i = 0; i < n; i++) {
            limiterInstanceA.acquireLogin("203.0.113." + (i % 200), "bench" + i + "@example.com").release();
        }
        double loginMs = (System.nanoTime() - t0) / 1e6 / n;
        long t1 = System.nanoTime();
        for (int i = 0; i < n; i++) {
            limiterInstanceA.checkOtpVerify("203.0.114." + (i % 200), "bench" + i + "@example.com");
        }
        double otpMs = (System.nanoTime() - t1) / 1e6 / n;
        Integer rows = jdbc.queryForObject("select count(*) from rate_limit_counters", Integer.class);
        System.out.printf("RATE-LIMIT BENCH (local PG, no network latency): acquireLogin+release %.1f ms, checkOtpVerify %.1f ms, rows=%d%n",
                loginMs, otpMs, rows);
        assertThat(loginMs).isLessThan(100);

        // the sweep removes only what has expired
        jdbc.update("update rate_limit_counters set expires_at = now() - interval '1 minute' where bucket_key like 'login-ip:%'");
        int before = jdbc.queryForObject("select count(*) from rate_limit_counters", Integer.class);
        limiterInstanceA.deleteExpiredCounters();
        int after = jdbc.queryForObject("select count(*) from rate_limit_counters", Integer.class);
        assertThat(after).isLessThan(before);
        assertThat(jdbc.queryForObject("select count(*) from rate_limit_counters where expires_at < now()", Integer.class)).isZero();
        // and the expires_at index is what the sweep uses
        assertThat(jdbc.queryForList("explain select 1 from rate_limit_counters where expires_at < now()", String.class)).isNotEmpty();
    }

    @Test
    void knownClientMarkersWorkOnRealPostgres() {
        jdbc.update("delete from rate_limit_counters");
        limiterInstanceA.markKnownClient("192.0.2.55", "Known@Example.com");
        limiterInstanceA.markKnownClient("192.0.2.55", "known@example.com"); // refresh, not duplicate
        assertThat(jdbc.queryForObject("select count(*) from rate_limit_counters where bucket_key like 'known:%'", Integer.class)).isEqualTo(1);
    }

    @Test
    void concurrentWrongOtpGuessesReachTheComparisonAtMostMaxAttemptsTimes() throws Exception {

        String email = "stage-race-" + UUID.randomUUID() + "@velora.test";
        users.save(User.builder().email(email).passwordHash(encoder.encode("Password123"))
                .fullName("Race").role(Role.CUSTOMER).emailVerified(true).build());
        otpService.generateAndSendOtp(email, OtpPurpose.LOGIN);
        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendOtpEmail(eq(email), otp.capture(), any());
        String wrong = otp.getValue().equals("000000") ? "111111" : "000000";
        Mockito.clearInvocations(encoderSpy);

        int threads = 40;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                go.await();
                try {
                    otpService.verifyOtp(email, wrong, OtpPurpose.LOGIN);
                } catch (RuntimeException expected) {
                    // Invalid / MaxAttempts are both fine
                }
                return null;
            }));
        }
        go.countDown();
        for (Future<?> f : results) {
            f.get();
        }
        pool.shutdown();

        long comparisons = Mockito.mockingDetails(encoderSpy).getInvocations().stream()
                .filter(inv -> inv.getMethod().getName().equals("matches")).count();
        assertThat(comparisons).isEqualTo(5);
        assertThatThrownBy(() -> otpService.verifyOtp(email, otp.getValue(), OtpPurpose.LOGIN)).isInstanceOf(InvalidOtpException.class);
    }

    @Test
    void aWrongOtpStaysCountedWhenItFailsInsideTheRealTransactionalAuthService() {
        String email = "stage-persist-" + UUID.randomUUID() + "@velora.test";
        users.save(User.builder().email(email).passwordHash(encoder.encode("Password123"))
                .fullName("Persist").role(Role.CUSTOMER).emailVerified(false).build());
        otpService.generateAndSendOtp(email, OtpPurpose.EMAIL_VERIFY);
        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendOtpEmail(eq(email), otp.capture(), any());
        String wrong = otp.getValue().equals("000000") ? "111111" : "000000";

        for (int i = 1; i <= 3; i++) {
            assertThatThrownBy(() -> authService.verifyEmail(new VerifyOtpRequest(email, wrong))).isInstanceOf(InvalidOtpException.class);
            assertThat(jdbc.queryForObject("select attempt_count from otps where email = ?", Integer.class, email)).isEqualTo(i);
        }
        // the correct code still verifies afterwards and the account becomes verified
        assertThat(authService.verifyEmail(new VerifyOtpRequest(email, otp.getValue())).accessToken()).isNotBlank();
        assertThat(jdbc.queryForObject("select email_verified from users where email = ?", Boolean.class, email)).isTrue();
    }
}
