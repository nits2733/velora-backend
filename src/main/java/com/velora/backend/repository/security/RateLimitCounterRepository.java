package com.velora.backend.repository.security;

import com.velora.backend.entity.security.RateLimitCounter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

/**
 * The three {@code @Query} statements are single-row/bulk UPDATE/DELETE statements with no derived-method
 * equivalent - the same exception to the no-{@code @Query} rule as the token repositories. They are the
 * whole point of the table: the conditional increment is one atomic statement, so concurrent requests on
 * any number of instances cannot both take the last slot.
 */
public interface RateLimitCounterRepository extends JpaRepository<RateLimitCounter, String> {

    /** Takes one slot if any is left. 1 = taken; 0 = the row is missing or already at the limit. */
    @Modifying
    @Query("update RateLimitCounter c set c.hits = c.hits + 1 where c.bucketKey = :key and c.hits < :limit")
    int tryIncrement(@Param("key") String key, @Param("limit") int limit);

    /** Gives a slot back (e.g. a login that turned out to be a correct password). Never goes below zero. */
    @Modifying
    @Query("update RateLimitCounter c set c.hits = c.hits - 1 where c.bucketKey = :key and c.hits > 0")
    int release(@Param("key") String key);

    /** A row whose window has not ended yet (expired rows linger until the sweep and must not count). */
    boolean existsByBucketKeyAndExpiresAtAfter(String bucketKey, Instant now);

    @Modifying
    @Query("update RateLimitCounter c set c.expiresAt = :expiresAt where c.bucketKey = :key")
    int refreshExpiry(@Param("key") String key, @Param("expiresAt") Instant expiresAt);

    @Modifying
    @Query("delete from RateLimitCounter c where c.expiresAt < :cutoff")

    int deleteExpired(@Param("cutoff") Instant cutoff);
}
