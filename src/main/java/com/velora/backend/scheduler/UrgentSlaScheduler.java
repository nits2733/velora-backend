package com.velora.backend.scheduler;

import com.velora.backend.config.NotificationProperties;
import com.velora.backend.service.notification.UrgentSlaAlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Looks for urgent requests that have outlived the SLA window and alerts admins once per request. */
@Component
@RequiredArgsConstructor
@Slf4j
public class UrgentSlaScheduler {

    private final UrgentSlaAlertService alertService;
    private final NotificationProperties properties;

    @Scheduled(fixedDelayString = "${app.notifications.sla-sweep-interval:PT1M}",
            initialDelayString = "${app.notifications.sla-sweep-interval:PT1M}")
    public void sweep() {
        if (!properties.isSlaAlertsEnabled()) {
            return;
        }
        try {
            int alerted = alertService.alertOverdue(Instant.now());
            if (alerted > 0) {
                log.info("Raised SLA-overdue alerts for {} urgent request(s)", alerted);
            }
        } catch (RuntimeException e) {
            log.error("Urgent SLA sweep failed: {}", e.getMessage());
        }
    }
}
