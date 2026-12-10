package com.velora.backend.dto.media;

/** Observability for the Cloudinary lifecycle: what is waiting, and what gave up. */
public record MediaCleanupStatusResponse(
        long unattachedUploads,
        long pendingCleanupTasks,
        long failedCleanupTasks
) {
}
