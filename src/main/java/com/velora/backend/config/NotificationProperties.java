package com.velora.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/** {@code app.notifications.*} */
@Configuration
@ConfigurationProperties(prefix = "app.notifications")
@Getter
@Setter
public class NotificationProperties {

    /** How long an urgent request may wait for a professional before it counts as overdue (from when it was created). */
    private Duration urgentSla = Duration.ofMinutes(30);

    /** Whether the background sweep that raises "urgent request overdue" alerts runs ({@code app.notifications.sla-alerts-enabled}). */
    private boolean slaAlertsEnabled = true;

}
