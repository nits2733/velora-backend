package com.velora.backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.velora.backend.dto.auth.VerifyOtpRequest;
import com.velora.backend.entity.auth.OtpPurpose;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidOtpException;
import com.velora.backend.exception.MaxOtpAttemptsException;
import com.velora.backend.exception.OtpExpiredException;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.auth.AuthService;
import com.velora.backend.service.auth.EmailService;
import com.velora.backend.service.auth.OtpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Whole-application regression tests for authentication abuse protection, on an in-memory database with the
 * real security chain, real services, real transactions and real shared rate-limit counters (only the
 * outgoing email is replaced, so the OTP can be read). The same scenarios run against PostgreSQL in
 * {@code com.velora.backend.staging.AuthAbuseStagingTest}.
 * <p>
 * The request's TCP peer is set to an address inside the configured trusted-proxy CIDR and the client IP comes from
 * the configured {@code CF-Connecting-IP} header; {@code X-Forwarded-For} is deliberately NOT trusted.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:abuse;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=20000",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.client-ip.header=CF-Connecting-IP",
        "app.client-ip.trusted-proxies=10.0.0.0/8",
        "app.media-cleanup.enabled=false",
        "app.notifications.sla-alerts-enabled=false",
        "app.otp.max-attempts=5"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuthAbuseProtectionTest {

    private static final String PASSWORD = "Password123";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired AuthService authService;
    @Autowired OtpService otpService;
    @Autowired PasswordEncoder encoder;
    @MockBean EmailService emailService;
    @SpyBean PasswordEncoder passwordEncoderSpy;

    @BeforeEach
    void clean() {
        jdbc.update("delete from rate_limit_counters");
        jdbc.update("delete from otps");
        Mockito.reset(emailService);
    }

    // ---- helpers -----------------------------------------------------------------------------------------

    private static String email(String tag) {
        return tag + "-" + UUID.randomUUID().toString().substring(0, 8) + "@velora.test";
    }

    /** A request arriving through the platform proxy (private peer) on behalf of {@code clientIp}. */
    private static RequestPostProcessor viaProxy(String clientIp) {
        return request -> {
            request.setRemoteAddr("10.1.2.3");
            request.addHeader("CF-Connecting-IP", clientIp);
            return request;
        };
    }

    private User saveUser(String email, Role role, boolean verified) {
        return users.save(User.builder().email(email).passwordHash(encoder.encode(PASSWORD))
                .fullName("Test User").role(role).emailVerified(verified).build());
    }

    private ResultActions login(String path, String email, String password, RequestPostProcessor from) throws Exception {
        return mvc.perform(post(path).with(from).contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private ResultActions submitOtp(String path, String email, String otp, RequestPostProcessor from) throws Exception {
        return mvc.perform(post(path).with(from).contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"otp\":\"" + otp + "\"}"));
    }

    private String lastOtp(String email) {
        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendOtpEmail(eq(email), otp.capture(), any());
        return otp.getValue();
    }

    private static String wrongGuessFor(String otp) {
        return otp.equals("000000") ? "111111" : "000000";
    }

    private int attemptCount(String email) {
        return jdbc.queryForObject("select coalesce(max(attempt_count), -1) from otps where email = ?", Integer.class, email);
    }

    // ---- 1-5: OTP attempts ------------------------------------------------------------------------------

    @Test
    void repeatedWrongOtpsEventuallyExhaustTheCodeAndEvenTheRightCodeIsThenRefused() throws Exception {
        String email = email("exhaust");
        saveUser(email, Role.CUSTOMER, true);
        otpService.generateAndSendOtp(email, OtpPurpose.LOGIN);
        String otp = lastOtp(email);

        for (int i = 1; i <= 5; i++) {
            submitOtp("/api/auth/verify-login-otp", email, wrongGuessFor(otp), viaProxy("198.51.100." + i))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Invalid OTP"));
        }
        submitOtp("/api/auth/verify-login-otp", email, wrongGuessFor(otp), viaProxy("198.51.100.77"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("Too many failed attempts. Please request a new OTP"));

        // the code is burned: the correct one no longer works either
        submitOtp("/api/auth/verify-login-otp", email, otp, viaProxy("198.51.100.78")).andExpect(status().isBadRequest());
    }

    @Test
    void failedAttemptsStayPersistedWhenTheExceptionPropagatesThroughEveryEntryPoint() {
        // login: OtpService inside AuthService.verifyLoginOtp's own transaction
        String loginEmail = email("persist-login");
        saveUser(loginEmail, Role.CUSTOMER, true);
        otpService.generateAndSendOtp(loginEmail, OtpPurpose.LOGIN);
        String loginOtp = lastOtp(loginEmail);
        for (int i = 1; i <= 3; i++) {
            assertThatThrownBy(() -> authService.verifyLoginOtp(new VerifyOtpRequest(loginEmail, wrongGuessFor(loginOtp))))
                    .isInstanceOf(InvalidOtpException.class);
            assertThat(attemptCount(loginEmail)).isEqualTo(i);
        }

        // email verification: AuthService.verifyEmail's transaction
        String verifyEmail = email("persist-verify");
        saveUser(verifyEmail, Role.CUSTOMER, false);
        otpService.generateAndSendOtp(verifyEmail, OtpPurpose.EMAIL_VERIFY);
        String verifyOtp = lastOtp(verifyEmail);
        for (int i = 1; i <= 3; i++) {
            assertThatThrownBy(() -> authService.verifyEmail(new VerifyOtpRequest(verifyEmail, wrongGuessFor(verifyOtp))))
                    .isInstanceOf(InvalidOtpException.class);
            assertThat(attemptCount(verifyEmail)).isEqualTo(i);
        }
    }

    @Test
    void passwordResetOtpIsAttemptLimitedToo() throws Exception {
        String email = email("reset");
        saveUser(email, Role.CUSTOMER, true);
        mvc.perform(post("/api/auth/forgot-password").with(viaProxy("203.0.113.1")).contentType("application/json")
                .content("{\"email\":\"" + email + "\"}")).andExpect(status().isOk());
        String otp = lastOtp(email);

        for (int i = 1; i <= 5; i++) {
            submitOtp("/api/auth/verify-reset-otp", email, wrongGuessFor(otp), viaProxy("203.0.113.1"))
                    .andExpect(status().isBadRequest());
            assertThat(attemptCount(email)).isEqualTo(i);
        }
        submitOtp("/api/auth/verify-reset-otp", email, wrongGuessFor(otp), viaProxy("203.0.113.1"))
                .andExpect(status().isTooManyRequests());
        submitOtp("/api/auth/verify-reset-otp", email, otp, viaProxy("203.0.113.1")).andExpect(status().isBadRequest());
    }

    @Test
    void aCorrectOtpStillWorksAfterSomeWrongOnesAndIsSingleUse() throws Exception {
        String email = email("success");
        saveUser(email, Role.CUSTOMER, true);
        otpService.generateAndSendOtp(email, OtpPurpose.LOGIN);
        String otp = lastOtp(email);

        submitOtp("/api/auth/verify-login-otp", email, wrongGuessFor(otp), viaProxy("203.0.113.2")).andExpect(status().isBadRequest());
        submitOtp("/api/auth/verify-login-otp", email, otp, viaProxy("203.0.113.2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
        submitOtp("/api/auth/verify-login-otp", email, otp, viaProxy("203.0.113.2")).andExpect(status().isBadRequest());
    }

    @Test
    void anExpiredOtpCannotBeUsed() throws Exception {
        String email = email("expired");
        saveUser(email, Role.CUSTOMER, true);
        otpService.generateAndSendOtp(email, OtpPurpose.LOGIN);
        String otp = lastOtp(email);
        jdbc.update("update otps set expires_at = ? where email = ?", java.sql.Timestamp.from(Instant.now().minusSeconds(60)), email);

        submitOtp("/api/auth/verify-login-otp", email, otp, viaProxy("203.0.113.3"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("OTP has expired. Request a new one"));
        assertThat(attemptCount(email)).isEqualTo(-1); // and it is gone
    }

    @Test
    void concurrentWrongGuessesCannotExceedTheAttemptLimit() throws Exception {
        String email = email("race");
        saveUser(email, Role.CUSTOMER, true);
        otpService.generateAndSendOtp(email, OtpPurpose.LOGIN);
        String otp = lastOtp(email);
        Mockito.clearInvocations(passwordEncoderSpy);

        int threads = 40;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Class<?>>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Class<?>> guess = () -> {
                go.await();
                try {
                    otpService.verifyOtp(email, wrongGuessFor(otp), OtpPurpose.LOGIN);
                    return null;
                } catch (RuntimeException e) {
                    return e.getClass();
                }
            };
            results.add(pool.submit(guess));
        }
        go.countDown();
        List<Class<?>> outcomes = new ArrayList<>();
        for (Future<Class<?>> f : results) {
            outcomes.add(f.get());
        }
        pool.shutdown();

        long comparisons = Mockito.mockingDetails(passwordEncoderSpy).getInvocations().stream()
                .filter(inv -> inv.getMethod().getName().equals("matches")).count();
        assertThat(comparisons).as("guesses that reached the comparison").isEqualTo(5);
        assertThat(outcomes).doesNotContainNull();
        assertThat(outcomes).allMatch(c -> c == InvalidOtpException.class || c == MaxOtpAttemptsException.class
                || c == OtpExpiredException.class);
        // and the code, now burned, is useless even to someone holding it
        assertThatThrownBy(() -> otpService.verifyOtp(email, otp, OtpPurpose.LOGIN)).isInstanceOf(InvalidOtpException.class);
    }

    // ---- 6-7: client IP ---------------------------------------------------------------------------------

    @Test
    void aForgedXForwardedForCannotResetTheBucketOfTheRealClient() throws Exception {
        String victim = email("forge");
        saveUser(victim, Role.CUSTOMER, true);
        String attackerIp = "198.51.100.10";

        for (int i = 0; i < 5; i++) {
            login("/api/auth/login", victim, "wrong-" + i, viaProxy(attackerIp)).andExpect(status().isUnauthorized());
        }
        for (int i = 0; i < 5; i++) {
            RequestPostProcessor forged = request -> {
                request.setRemoteAddr("10.1.2.3");
                request.addHeader("CF-Connecting-IP", attackerIp);
                request.addHeader("X-Forwarded-For", "192.0.2." + (int) (Math.random() * 250) + ", 1.2.3.4");
                return request;
            };
            login("/api/auth/login", victim, "guess-" + i, forged)
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().exists("Retry-After"));
        }
    }

    @Test
    void forwardedHeadersAreIgnoredWhenThePeerIsNotAConfiguredTrustedProxy() throws Exception {
        String victim = email("direct");
        saveUser(victim, Role.CUSTOMER, true);
        // A direct internet peer claims a different client IP on every request; the header must not count.
        for (int i = 0; i < 5; i++) {
            int n = i;
            RequestPostProcessor spoof = request -> {
                request.setRemoteAddr("8.8.8.8");
                request.addHeader("CF-Connecting-IP", "198.51.100." + (100 + n));
                return request;
            };
            login("/api/auth/login", victim, "wrong-" + i, spoof).andExpect(status().isUnauthorized());
        }
        RequestPostProcessor spoof = request -> {
            request.setRemoteAddr("8.8.8.8");
            request.addHeader("CF-Connecting-IP", "198.51.100.200");
            return request;
        };
        login("/api/auth/login", victim, "wrong-again", spoof).andExpect(status().isTooManyRequests());
    }

    @Test
    void differentLegitimateClientsDoNotShareAnIpBucket() throws Exception {
        String a = email("client-a");
        String b = email("client-b");
        saveUser(a, Role.CUSTOMER, true);
        saveUser(b, Role.CUSTOMER, true);

        for (int i = 0; i < 5; i++) {
            login("/api/auth/login", a, "wrong-" + i, viaProxy("198.51.100.21")).andExpect(status().isUnauthorized());
        }
        login("/api/auth/login", a, "wrong", viaProxy("198.51.100.21")).andExpect(status().isTooManyRequests());

        // a different client IP, and a different account from the same blocked IP's neighbour, are unaffected
        login("/api/auth/login", a, "wrong", viaProxy("198.51.100.22")).andExpect(status().isUnauthorized());
        login("/api/auth/login", b, PASSWORD, viaProxy("198.51.100.23")).andExpect(status().isOk());
    }

    // ---- 9-10: login, registration and resend abuse ------------------------------------------------------

    @Test
    void loginBruteForceIsRestrictedAndTheRightPasswordIsNotPenalised() throws Exception {
        String email = email("brute");
        saveUser(email, Role.CUSTOMER, true);
        String ip = "198.51.100.31";

        for (int i = 0; i < 5; i++) {
            login("/api/auth/login", email, "wrong-" + i, viaProxy(ip)).andExpect(status().isUnauthorized());
        }
        login("/api/auth/login", email, "wrong-5", viaProxy(ip)).andExpect(status().isTooManyRequests());
        // the throttle is temporary and per window, never a permanent lock: Retry-After says when it lifts
        login("/api/auth/login", email, PASSWORD, viaProxy(ip))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void successfulLoginsDoNotUseUpTheFailureBudget() throws Exception {
        String email = email("steady");
        saveUser(email, Role.CUSTOMER, true);
        String ip = "198.51.100.32";
        for (int i = 0; i < 5; i++) {
            jdbc.update("delete from otps"); // sidestep the 60s OTP resend cooldown, which is not under test
            login("/api/auth/login", email, PASSWORD, viaProxy(ip)).andExpect(status().isOk());
        }
        login("/api/auth/login", email, "wrong", viaProxy(ip)).andExpect(status().isUnauthorized());
    }

    @Test
    void adminLoginBruteForceIsRestricted() throws Exception {
        String admin = email("admin");
        saveUser(admin, Role.ADMIN, true);
        String ip = "198.51.100.41";
        for (int i = 0; i < 5; i++) {
            login("/api/auth/admin/login", admin, "wrong-" + i, viaProxy(ip)).andExpect(status().isUnauthorized());
        }
        login("/api/auth/admin/login", admin, "wrong-5", viaProxy(ip)).andExpect(status().isTooManyRequests());
    }

    @Test
    void aCustomerProbingTheAdminLoginIsCountedAndStillGetsTheGenericError() throws Exception {
        String customer = email("probe");
        saveUser(customer, Role.CUSTOMER, true);
        for (int i = 0; i < 5; i++) {
            login("/api/auth/admin/login", customer, PASSWORD, viaProxy("198.51.100.42"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password"));
        }
        login("/api/auth/admin/login", customer, PASSWORD, viaProxy("198.51.100.42")).andExpect(status().isTooManyRequests());
    }

    @Test
    void limitedAndUnlimitedAnswersDoNotRevealWhetherTheAccountExists() throws Exception {
        String real = email("real");
        String ghost = email("ghost");
        saveUser(real, Role.CUSTOMER, true);
        for (String target : new String[]{real, ghost}) {
            for (int i = 0; i < 5; i++) {
                login("/api/auth/login", target, "wrong-" + i, viaProxy("198.51.100.51"))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.message").value("Invalid email or password"));
                if (i == 4) {
                    login("/api/auth/login", target, "wrong", viaProxy("198.51.100.51"))
                            .andExpect(status().isTooManyRequests())
                            .andExpect(jsonPath("$.message").value("Too many sign-in attempts. Please wait a while before trying again."));
                }
            }
        }
    }

    @Test
    void registrationIsLimitedPerAddressAndPerIp() throws Exception {
        String target = email("signup");
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/auth/register").with(viaProxy("198.51.100." + (60 + i))).contentType("application/json")
                    .content("{\"email\":\"" + target + "\",\"password\":\"Password123\",\"fullName\":\"X\",\"role\":\"CUSTOMER\"}"))
                    .andExpect(status().is(i == 0 ? 201 : 409));
        }
        // per-address limit holds across different client IPs
        mvc.perform(post("/api/auth/register").with(viaProxy("198.51.100.99")).contentType("application/json")
                .content("{\"email\":\"" + target + "\",\"password\":\"Password123\",\"fullName\":\"X\",\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isTooManyRequests());

        // per-IP limit holds across different addresses
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/register").with(viaProxy("198.51.100.120")).contentType("application/json")
                    .content("{\"email\":\"" + email("bulk") + "\",\"password\":\"Password123\",\"fullName\":\"X\",\"role\":\"CUSTOMER\"}"))
                    .andExpect(status().isCreated());
        }
        mvc.perform(post("/api/auth/register").with(viaProxy("198.51.100.120")).contentType("application/json")
                .content("{\"email\":\"" + email("bulk") + "\",\"password\":\"Password123\",\"fullName\":\"X\",\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void resendAndForgotPasswordAreLimitedWithoutRevealingWhoIsRegistered() throws Exception {
        String real = email("rl-real");
        String ghost = email("rl-ghost");
        saveUser(real, Role.CUSTOMER, false);

        for (String path : new String[]{"/api/auth/resend-verification-otp", "/api/auth/forgot-password"}) {
            for (String target : new String[]{real, ghost}) {
                jdbc.update("delete from rate_limit_counters where bucket_key like 'resend-ip%' or bucket_key like 'forgot-ip%'");
                for (int i = 0; i < 5; i++) {
                    mvc.perform(post(path).with(viaProxy("198.51.100.70")).contentType("application/json")
                                    .content("{\"email\":\"" + target + "\"}"))
                            .andExpect(status().isOk());
                }
                mvc.perform(post(path).with(viaProxy("198.51.100.71")).contentType("application/json")
                                .content("{\"email\":\"" + target + "\"}"))
                        .andExpect(status().isTooManyRequests());
                jdbc.update("delete from rate_limit_counters");
            }
        }
    }

    @Test
    void aDistributedAttackOnOneAccountDoesNotLockOutItsOwnerOnAKnownNetwork() throws Exception {
        String victim = email("ddos");
        saveUser(victim, Role.CUSTOMER, true);
        String home = "198.51.100.90";
        // the owner has signed in from home before
        login("/api/auth/login", victim, PASSWORD, viaProxy(home)).andExpect(status().isOk());
        submitOtp("/api/auth/verify-login-otp", victim, lastOtp(victim), viaProxy(home)).andExpect(status().isOk());

        // 30 strangers, one wrong guess each
        for (int i = 0; i < 30; i++) {
            login("/api/auth/login", victim, "guess", viaProxy("203.0.113." + (i + 1))).andExpect(status().isUnauthorized());
        }
        // a 31st stranger is now throttled, with a bounded wait
        login("/api/auth/login", victim, "guess", viaProxy("203.0.113.100"))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));

        // the owner at home still gets in
        jdbc.update("delete from otps");
        login("/api/auth/login", victim, PASSWORD, viaProxy(home)).andExpect(status().isOk());
    }

    @Test
    void loginCodesRequestedByAPasswordHolderAreCappedPerAccount() throws Exception {
        String email = email("otpcap");
        saveUser(email, Role.CUSTOMER, true);
        for (int i = 0; i < 6; i++) {
            jdbc.update("delete from otps"); // sidestep the 60s resend cooldown, which is not under test
            login("/api/auth/login", email, PASSWORD, viaProxy("198.51.100.95")).andExpect(status().isOk());
        }
        jdbc.update("delete from otps");
        login("/api/auth/login", email, PASSWORD, viaProxy("198.51.100.96"))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
    }

    @Test
    void theClientIpDiagnosticIsAdminOnlyAndShowsWhichIpWouldBeUsed() throws Exception {
        RequestPostProcessor forged = request -> {
            request.setRemoteAddr("10.1.2.3");
            request.addHeader("CF-Connecting-IP", "198.51.100.77");
            request.addHeader("X-Forwarded-For", "6.6.6.6, 198.51.100.77");
            return request;
        };
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/system/client-ip")
                        .with(com.velora.backend.controller.common.WebLayerSupport.as(1L, Role.CUSTOMER)).with(forged))
                .andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/system/client-ip")
                        .with(com.velora.backend.controller.common.WebLayerSupport.as(1L, Role.ADMIN)).with(forged))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedClientIp").value("198.51.100.77"))
                .andExpect(jsonPath("$.peerAddress").value("10.1.2.3"))
                .andExpect(jsonPath("$.peerIsTrustedProxy").value(true))
                .andExpect(jsonPath("$.source").value("header CF-Connecting-IP"))
                .andExpect(jsonPath("$.xForwardedFor[0]").value("6.6.6.6, 198.51.100.77"));
    }

    // ---- 11: the normal flows still work ----------------------------------------------------------------


    @Test
    void registrationVerificationLoginRefreshAndPasswordRecoveryStillWork() throws Exception {
        String email = email("flow");
        RequestPostProcessor ip = viaProxy("203.0.113.50");

        mvc.perform(post("/api/auth/register").with(ip).contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"Password123\",\"fullName\":\"Flow\",\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isCreated());
        submitOtp("/api/auth/verify-email", email, lastOtp(email), ip).andExpect(status().isOk());

        jdbc.update("delete from otps");
        login("/api/auth/login", email, PASSWORD, ip).andExpect(status().isOk());
        String refresh = json.readTree(submitOtp("/api/auth/verify-login-otp", email, lastOtp(email), ip)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("refreshToken").asText();
        mvc.perform(post("/api/auth/refresh").with(ip).contentType("application/json")
                .content("{\"refreshToken\":\"" + refresh + "\"}")).andExpect(status().isOk());

        jdbc.update("delete from otps");
        mvc.perform(post("/api/auth/forgot-password").with(ip).contentType("application/json")
                .content("{\"email\":\"" + email + "\"}")).andExpect(status().isOk());
        String resetToken = json.readTree(submitOtp("/api/auth/verify-reset-otp", email, lastOtp(email), ip)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("resetToken").asText();
        mvc.perform(post("/api/auth/reset-password").with(ip).contentType("application/json")
                .content("{\"resetToken\":\"" + resetToken + "\",\"newPassword\":\"NewPassword456\"}")).andExpect(status().isOk());
        jdbc.update("delete from otps");
        login("/api/auth/login", email, "NewPassword456", ip).andExpect(status().isOk());
    }
}
