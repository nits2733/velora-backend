package com.velora.backend.entity.security;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

/**
 * One fixed-window counter. The id is assigned (it encodes scope, identifier and window), so the entity
 * implements {@link Persistable}: a new row is INSERTed directly, with no preceding SELECT/merge, which is
 * what lets two instances race to create the same row and have the loser fail cleanly on the primary key.
 */
@Entity
@Table(name = "rate_limit_counters")
@Getter
@NoArgsConstructor
public class RateLimitCounter implements Persistable<String> {

    @Id
    @Column(name = "bucket_key", length = 255)
    private String bucketKey;

    @Column(nullable = false)
    private int hits;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Transient
    private boolean isNew = true;

    public RateLimitCounter(String bucketKey, int hits, Instant expiresAt) {
        this.bucketKey = bucketKey;
        this.hits = hits;
        this.expiresAt = expiresAt;
    }

    @Override
    public String getId() {
        return bucketKey;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }
}
