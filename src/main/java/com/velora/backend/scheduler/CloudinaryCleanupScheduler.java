package com.velora.backend.scheduler;

import com.velora.backend.config.MediaCleanupProperties;
import com.velora.backend.service.media.CloudinaryCleanupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Drains the Cloudinary cleanup queue after the transactions that filled it have committed. */
@Component
@RequiredArgsConstructor
@Slf4j
public class CloudinaryCleanupScheduler {

    private final CloudinaryCleanupService cleanupService;
    private final MediaCleanupProperties properties;

    // fixedDelay: a slow sweep never overlaps the next one. Deliberately not @Transactional (see the service).
    @Scheduled(fixedDelayString = "${app.media-cleanup.sweep-interval:PT1M}", initialDelayString = "${app.media-cleanup.sweep-interval:PT1M}")
    public void sweep() {
        if (!properties.isEnabled()) {
            return;
        }
        try {
            cleanupService.expireUnattachedUploads();
            cleanupService.processDue();

        } catch (RuntimeException e) {
            log.error("Cloudinary cleanup sweep failed: {}", e.getMessage());
        }
    }
}
