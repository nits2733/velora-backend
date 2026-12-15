package com.velora.backend.service.common;

import com.velora.backend.config.RateLimitProperties;
import com.velora.backend.exception.RateLimitExceededException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The limiter against real shared counters (database rows, committed per call). "Another instance" is a
 * second {@code RateLimiterService} with its own clock and no shared memory - the only thing the two have in
 * common is the table, which is exactly what multiple backend instances share in production.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:ratelimit;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=20000"})
@Import({RateLimitStore.class, RateLimitCounterOps.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RateLimiterServiceTest {

    @Autowired RateLimitStore store;
    @Autowired RateLimitCounterOps ops;

    @Autowired JdbcTemplate jdbc;

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T10:00:00Z"));
    private final Clock clock = new Clock() {
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    };
    private RateLimiterService limiter;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from rate_limit_counters");
        limiter = new RateLimiterService(new RateLimitProperties(), store, clock);
    }

    private RateLimiterService.Limit limit(String id, int capacity) {
        return new RateLimiterService.Limit("t", id, capacity, Duration.ofMinutes(1));
    }

    @Test
    void admitsUpToCapacityThenRefusesWithTheTimeUntilTheWindowEnds() {
        limiter.acquire("nope", limit("a", 2));
        limiter.acquire("nope", limit("a", 2));

        assertThatThrownBy(() -> limiter.acquire("nope", limit("a", 2)))
                .isInstanceOfSatisfying(RateLimitExceededException.class,
                        e -> assertThat(e.getRetryAfterSeconds()).isEqualTo(60));
        now.set(now.get().plusSeconds(45));
        assertThatThrownBy(() -> limiter.acquire("nope", limit("a", 2)))
                .isInstanceOfSatisfying(RateLimitExceededException.class,
                        e -> assertThat(e.getRetryAfterSeconds()).isEqualTo(15));
    }

    @Test
    void aNewWindowStartsFresh() {
        limiter.acquire("nope", limit("a", 1));
        assertThatThrownBy(() -> limiter.acquire("nope", limit("a", 1))).isInstanceOf(RateLimitExceededException.class);

        now.set(now.get().plusSeconds(61));

        assertThatCode(() -> limiter.acquire("nope", limit("a", 1))).doesNotThrowAnyException();
    }

    @Test
    void differentIdentifiersNeverShareABucket() {
        limiter.acquire("nope", limit("client-1", 1));
        assertThatCode(() -> limiter.acquire("nope", limit("client-2", 1))).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.acquire("nope", limit("client-1", 1))).isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void aRefusalByOneLimitGivesBackTheSlotsTakenFromTheOthers() {
        limiter.acquire("nope", limit("full", 1));

        assertThatThrownBy(() -> limiter.acquire("nope", limit("fresh", 5), limit("full", 1)))
                .isInstanceOf(RateLimitExceededException.class);

        // "fresh" was charged then refunded, so all five of its slots are still there
        for (int i = 0; i < 5; i++) {
            limiter.acquire("nope", limit("fresh", 5));
        }
        assertThatThrownBy(() -> limiter.acquire("nope", limit("fresh", 5))).isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void releasingAPermitHandsItsSlotBackExactlyOnce() {
        RateLimiterService.Permit permit = limiter.acquire("nope", limit("p", 1));
        permit.release();
        permit.release(); // idempotent: must not mint a second slot

        limiter.acquire("nope", limit("p", 1));
        assertThatThrownBy(() -> limiter.acquire("nope", limit("p", 1))).isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void anotherInstanceSharesTheSameCountersAndSeesTheSameExhaustion() {
        // a second "instance": its own service and store objects and its own (slightly skewed) clock
        Clock skewed = Clock.offset(clock, Duration.ofSeconds(2));
        RateLimiterService instanceB = new RateLimiterService(new RateLimitProperties(), new RateLimitStore(ops), skewed);

        limiter.acquire("nope", limit("shared", 3));
        instanceB.acquire("nope", limit("shared", 3));
        limiter.acquire("nope", limit("shared", 3));

        assertThatThrownBy(() -> instanceB.acquire("nope", limit("shared", 3))).isInstanceOf(RateLimitExceededException.class);
        assertThatThrownBy(() -> limiter.acquire("nope", limit("shared", 3))).isInstanceOf(RateLimitExceededException.class);
        assertThat(jdbc.queryForObject("select sum(hits) from rate_limit_counters", Integer.class)).isEqualTo(3);
    }

    @Test
    void accountKeysIgnoreCaseAndWhitespaceAndAreStoredHashed() {
        for (int i = 0; i < 3; i++) {
            limiter.checkRegister("203.0.113." + i, i == 0 ? "Victim@Example.com" : i == 1 ? " victim@example.com " : "VICTIM@EXAMPLE.COM");
        }
        assertThatThrownBy(() -> limiter.checkRegister("203.0.113.9", "victim@example.com"))
                .isInstanceOf(RateLimitExceededException.class);
        assertThat(jdbc.queryForList("select bucket_key from rate_limit_counters", String.class))
                .noneMatch(k -> k.toLowerCase().contains("victim") || k.contains("@"));
    }

    @Test
    void concurrentCallersAreAdmittedExactlyUpToTheLimit() throws Exception {
        int threads = 60;
        int capacity = 7;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Boolean> call = () -> {
                go.await();
                try {
                    limiter.acquire("nope", limit("race", capacity));
                    return true;
                } catch (RateLimitExceededException e) {
                    return false;
                }
            };
            results.add(pool.submit(call));
        }
        go.countDown();
        long admitted = 0;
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
    void aClientThatCompletedASignInIsNotHeldOutByStrangersFailuresAgainstTheAccount() {
        RateLimitProperties props = new RateLimitProperties();
        String victim = "victim@example.com";
        // 30 failures from 30 different strangers exhaust the all-IPs account ceiling
        for (int i = 0; i < props.getLoginAccountCapacity(); i++) {
            limiter.acquireLogin("198.51.100." + i, victim);
        }
        assertThatThrownBy(() -> limiter.acquireLogin("203.0.113.200", victim)).isInstanceOf(RateLimitExceededException.class);

        // the victim's own, previously-signed-in network is unaffected
        limiter.markKnownClient("192.0.2.10", victim);
        assertThatCode(() -> limiter.acquireLogin("192.0.2.10", victim)).doesNotThrowAnyException();
        // ...and is still subject to its own strict per-(account, IP) limit
        for (int i = 1; i < props.getLoginAccountIpCapacity(); i++) {
            limiter.acquireLogin("192.0.2.10", victim);
        }
        assertThatThrownBy(() -> limiter.acquireLogin("192.0.2.10", victim)).isInstanceOf(RateLimitExceededException.class);
        // a different stranger still hits the ceiling
        assertThatThrownBy(() -> limiter.acquireLogin("203.0.113.201", victim)).isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void aKnownClientMarkerExpiresAndIsRenewedBySignIns() {
        RateLimitProperties props = new RateLimitProperties();
        limiter.markKnownClient("192.0.2.20", "a@example.com");
        now.set(now.get().plus(props.getKnownClientTtl()).minusSeconds(60));
        limiter.markKnownClient("192.0.2.20", "a@example.com"); // renewed
        now.set(now.get().plusSeconds(3600));
        assertThat(jdbc.queryForObject("select count(*) from rate_limit_counters where bucket_key like 'known:%' and expires_at > ?",
                Integer.class, java.sql.Timestamp.from(now.get()))).isEqualTo(1);
        now.set(now.get().plus(props.getKnownClientTtl()));
        assertThat(jdbc.queryForObject("select count(*) from rate_limit_counters where bucket_key like 'known:%' and expires_at > ?",
                Integer.class, java.sql.Timestamp.from(now.get()))).isZero();
    }

    @Test
    void aFloodingIpIsRefusedBeforeItCanCreateAccountKeyedRows() {
        RateLimitProperties props = new RateLimitProperties();
        for (int i = 0; i < props.getLoginIpCapacity(); i++) {
            limiter.acquireLogin("198.51.100.9", "user" + i + "@example.com");
        }
        int rowsBefore = jdbc.queryForObject("select count(*) from rate_limit_counters", Integer.class);

        for (int i = 0; i < 25; i++) {
            int n = i;
            assertThatThrownBy(() -> limiter.acquireLogin("198.51.100.9", "fresh" + n + "@example.com"))
                    .isInstanceOf(RateLimitExceededException.class);
        }

        assertThat(jdbc.queryForObject("select count(*) from rate_limit_counters", Integer.class)).isEqualTo(rowsBefore);
    }

    @Test
    void loginCodesPerAccountAreCapped() {
        RateLimitProperties props = new RateLimitProperties();
        for (int i = 0; i < props.getLoginOtpIssueCapacity(); i++) {
            limiter.checkLoginOtpIssue("Some@Example.com");
        }
        assertThatThrownBy(() -> limiter.checkLoginOtpIssue(" some@example.com "))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void whenTheDatabaseFailsTheLimiterFailsClosedInsteadOfAdmittingTheRequest() {
        RateLimitStore broken = org.mockito.Mockito.mock(RateLimitStore.class);
        org.mockito.Mockito.when(broken.tryConsumeAll(org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.any()))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"));
        RateLimiterService failing = new RateLimiterService(new RateLimitProperties(), broken, clock);

        assertThatThrownBy(() -> failing.acquireLogin("198.51.100.1", "a@example.com"))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    @Test
    void expiredWindowsAreSweptAndLiveOnesKept() {


        limiter.acquire("nope", limit("old", 5));
        now.set(now.get().plusSeconds(600));
        limiter.acquire("nope", limit("new", 5));

        limiter.deleteExpiredCounters();

        assertThat(jdbc.queryForList("select bucket_key from rate_limit_counters", String.class))
                .hasSize(1).allMatch(k -> k.startsWith("t:new:"));
    }
}
