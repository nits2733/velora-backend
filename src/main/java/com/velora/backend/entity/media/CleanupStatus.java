package com.velora.backend.entity.media;

public enum CleanupStatus {
    /** Waiting to be destroyed (or waiting for the next retry). */
    PENDING,
    /** Gave up after the maximum number of attempts; kept for an operator to inspect. */
    FAILED
}
