package com.velora.backend.service.common;

import com.velora.backend.entity.security.RateLimitCounter;
import com.velora.backend.repository.security.RateLimitCounterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Every operation is one short transaction that commits on its own ({@code REQUIRES_NEW}), so a counted attempt
 * stays counted even when the request that made it later fails and rolls its own transaction back - the same trap
 * that silently reset OTP attempt counts. A separate bean from {@link RateLimitStore} so calls go through the
 * transactional proxy.
 * <p>
 * All of one request's limits are taken in a SINGLE transaction: one connection checkout and one commit instead of
 * one per limit, and all-or-nothing for free - a refusal rolls the whole transaction back, so slots taken from the
 * other limits and any rows created for them vanish without compensating writes. Specs are processed in key order
 * so two requests can never lock the same rows in opposite orders (no deadlocks).
 */
@Service
@RequiredArgsConstructor
class RateLimitCounterOps {

    /** One limit to take: the window-qualified key, its capacity, when the window ends, and an optional waiver. */
    record Spec(String key, int limit, Instant windowEnd, String skipIfMarkedKey) {
    }

    /** The request was refused by {@code spec}; thrown to roll the transaction back. */
    static final class Refused extends RuntimeException {
        private final transient Spec spec;

        Refused(Spec spec) {
            super(null, null, false, false);
            this.spec = spec;
        }

        Spec spec() {
            return spec;
        }
    }

    /** Two requests created the same first-hit row at once; the loser rolls back and is retried. */
    static final class InsertRace extends RuntimeException {
        InsertRace() {
            super(null, null, false, false);
        }
    }

    private final RateLimitCounterRepository repository;

    /**
     * Takes one slot from every spec (skipping any waived by a live marker) and returns the keys it took.
     *
     * @throws Refused    a limit is exhausted - nothing was taken
     * @throws InsertRace lost a race creating a row - nothing was taken; retry
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<String> consumeAll(List<Spec> specs, Instant now) {
        List<Spec> ordered = new ArrayList<>(specs);
        ordered.sort(Comparator.comparing(Spec::key));
        List<String> taken = new ArrayList<>();
        for (Spec spec : ordered) {
            if (spec.skipIfMarkedKey() != null && repository.existsByBucketKeyAndExpiresAtAfter(spec.skipIfMarkedKey(), now)) {
                continue;
            }
            if (spec.limit() <= 0) {
                throw new Refused(spec);
            }
            if (repository.tryIncrement(spec.key(), spec.limit()) == 1) {
                taken.add(spec.key());
                continue;
            }
            if (repository.existsById(spec.key())) {
                throw new Refused(spec); // the row is there and already at its limit
            }
            try {
                repository.saveAndFlush(new RateLimitCounter(spec.key(), 1, spec.windowEnd()));
            } catch (DataIntegrityViolationException raced) {
                throw new InsertRace();
            }
            taken.add(spec.key());
        }
        return taken;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void releaseAll(List<String> keys) {
        keys.stream().sorted().forEach(repository::release);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int refreshExpiry(String key, Instant expiresAt) {
        return repository.refreshExpiry(key, expiresAt);
    }

    /** Throws {@code DataIntegrityViolationException} when another request created the row first. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insertFirstHit(String key, Instant expiresAt) {
        repository.saveAndFlush(new RateLimitCounter(key, 1, expiresAt));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteExpired(Instant cutoff) {
        return repository.deleteExpired(cutoff);
    }
}
