package com.velora.backend.service.common;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Shared, atomic fixed-window counters in PostgreSQL. Safe across instances and restarts because the only state
 * is the {@code rate_limit_counters} row, and every change to it is a conditional statement inside one short
 * transaction (see {@link RateLimitCounterOps}).
 */
@Service
@RequiredArgsConstructor
public class RateLimitStore {

    private static final int MAX_INSERT_RACES = 3;

    private final RateLimitCounterOps ops;

    /** Outcome of {@link #tryConsumeAll}: either the keys taken, or the spec that refused. */
    public record Result(List<String> taken, RateLimitCounterOps.Spec refusedBy) {
        public boolean admitted() {
            return refusedBy == null;
        }
    }

    /**
     * Takes one slot from every spec in one transaction, or none. Atomic: with a limit of N, N concurrent
     * callers across any number of instances are admitted and the rest refused.
     */
    Result tryConsumeAll(List<RateLimitCounterOps.Spec> specs, Instant now) {
        for (int attempt = 0; attempt < MAX_INSERT_RACES; attempt++) {
            try {
                return new Result(ops.consumeAll(specs, now), null);
            } catch (RateLimitCounterOps.Refused refused) {
                return new Result(List.of(), refused.spec());
            } catch (RateLimitCounterOps.InsertRace raced) {
                // Another request created a first-hit row between our check and insert; go round again.
            }
        }
        // Repeated lost races means very heavy contention on a brand-new key - refuse rather than admit.
        return new Result(List.of(), specs.get(0));
    }

    public void release(List<String> keys) {
        if (!keys.isEmpty()) {
            ops.releaseAll(keys);
        }
    }


    /**
     * Creates the marker row, or extends it if it is already there. Markers are plain rows (hits stay 1) kept
     * until {@code expiresAt}; the same sweep that removes spent windows removes them.
     */
    public void mark(String key, Instant expiresAt) {
        if (ops.refreshExpiry(key, expiresAt) > 0) {
            return;
        }
        try {
            ops.insertFirstHit(key, expiresAt);
        } catch (DataIntegrityViolationException raced) {
            ops.refreshExpiry(key, expiresAt);
        }
    }

    public int deleteExpired(Instant cutoff) {
        return ops.deleteExpired(cutoff);
    }
}
