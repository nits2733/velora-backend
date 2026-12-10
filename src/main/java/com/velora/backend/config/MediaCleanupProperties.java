package com.velora.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/** Tuning for the Cloudinary cleanup queue ({@code app.media-cleanup.*}). */
@Configuration
@ConfigurationProperties(prefix = "app.media-cleanup")
@Getter
@Setter
public class MediaCleanupProperties {

    /** Switch the scheduler off (the queue keeps filling and is drained once re-enabled). */
    private boolean enabled = true;
    /** Attempts before a task is parked as FAILED. */
    private int maxAttempts = 8;
    /** Tasks processed per sweep. */
    private int batchSize = 50;
    /** Delay after the first failure; doubles on each further failure. */
    private Duration initialBackoff = Duration.ofMinutes(1);
    private Duration maxBackoff = Duration.ofHours(6);
    /** Pause between sweeps. */
    private Duration sweepInterval = Duration.ofMinutes(1);
    /** How long an upload into an admin-managed folder may stay unattached before it is queued for destruction. */
    private Duration unattachedTtl = Duration.ofHours(24);
}
