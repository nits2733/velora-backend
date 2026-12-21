package com.velora.backend.security;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.AuthenticationFailedException;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.auth.EmailService;
import com.velora.backend.service.auth.GoogleTokenVerifier;
import com.velora.backend.service.auth.RefreshTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Hardening: framework errors, token vs password change, Google linking, single-use refresh. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hardening;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=20000",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.media-cleanup.enabled=false",
        "app.notifications.sla-alerts-enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class HardeningIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JwtService jwtService;
    @Autowired RefreshTokenService refreshTokens;
    @MockBean EmailService emailService;
    @MockBean GoogleTokenVerifier googleVerifier;

    private User user(boolean verified, Instant passwordChangedAt) {
        return users.save(User.builder().email(UUID.randomUUID() + "@velora.test").passwordHash("old-hash")
                .fullName("T").role(Role.CUSTOMER).emailVerified(verified).passwordChangedAt(passwordChangedAt).build());
    }

    private String bearer(User u) {
        return "Bearer " + jwtService.generateToken(UserPrincipal.fromEntity(u));
    }

    @Test
    void unknownPathAndWrongMethodAreNot500() throws Exception {
        String auth = bearer(user(true, null));
        mvc.perform(get("/api/definitely/not/here").header("Authorization", auth)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/users/profile").header("Authorization", auth)).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/api/users/profile").header("Authorization", auth).contentType("text/plain").content("x"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void tokenIssuedBeforeAPasswordChangeStopsWorking() throws Exception {
        User changedLater = user(true, Instant.now().plus(1, ChronoUnit.HOURS));
        mvc.perform(get("/api/users/profile").header("Authorization", bearer(changedLater))).andExpect(status().isUnauthorized());

        User changedBefore = user(true, Instant.now().minus(1, ChronoUnit.HOURS));
        mvc.perform(get("/api/users/profile").header("Authorization", bearer(changedBefore))).andExpect(status().isOk());

        User never = user(true, null);
        mvc.perform(get("/api/users/profile").header("Authorization", bearer(never))).andExpect(status().isOk());
    }

    private GoogleIdToken.Payload payload(String email) {
        GoogleIdToken.Payload p = new GoogleIdToken.Payload();
        p.setSubject("g-" + UUID.randomUUID());
        p.setEmail(email);
        p.setEmailVerified(true);
        return p;
    }

    @Test
    void linkingGoogleToAnUnverifiedPasswordAccountDropsTheOldPassword() throws Exception {
        User pre = user(false, null);
        when(googleVerifier.verify("tok")).thenReturn(payload(pre.getEmail()));
        mvc.perform(post("/api/auth/google").contentType("application/json").content("{\"idToken\":\"tok\"}"))
                .andExpect(status().isOk());
        User after = users.findById(pre.getId()).orElseThrow();
        assertThat(after.getPasswordHash()).isNotEqualTo("old-hash");
        assertThat(after.isEmailVerified()).isTrue();
        assertThat(after.getGoogleId()).isNotNull();
    }

    @Test
    void linkingGoogleToAVerifiedAccountKeepsItsPassword() throws Exception {
        User owner = user(true, null);
        when(googleVerifier.verify("tok2")).thenReturn(payload(owner.getEmail()));
        mvc.perform(post("/api/auth/google").contentType("application/json").content("{\"idToken\":\"tok2\"}"))
                .andExpect(status().isOk());
        assertThat(users.findById(owner.getId()).orElseThrow().getPasswordHash()).isEqualTo("old-hash");
    }

    @Test
    void aRefreshTokenCanBeUsedByOnlyOneOfTwoParallelRequests() throws Exception {
        User u = user(true, null);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 15; i++) {
                String raw = refreshTokens.issue(u);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Boolean>> r = List.of(pool.submit(() -> use(go, raw)), pool.submit(() -> use(go, raw)));
                go.countDown();
                assertThat(List.of(r.get(0).get(), r.get(1).get())).containsExactlyInAnyOrder(true, false);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private boolean use(CountDownLatch go, String raw) throws InterruptedException {
        go.await();
        try {
            refreshTokens.consumeAndRotate(raw);
            return true;
        } catch (AuthenticationFailedException e) {
            return false;
        }
    }
}
