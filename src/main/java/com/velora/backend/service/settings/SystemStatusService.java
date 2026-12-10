package com.velora.backend.service.settings;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.velora.backend.dto.settings.SystemStatusResponse;
import com.velora.backend.dto.settings.SystemStatusResponse.Component;
import com.velora.backend.dto.settings.SystemStatusResponse.Status;
import com.velora.backend.entity.media.CleanupStatus;
import com.velora.backend.repository.media.CloudinaryCleanupTaskRepository;
import com.velora.backend.service.notification.PushSender;
import com.velora.backend.service.notification.PushStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.lang.management.ManagementFactory;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Live checks behind the Settings "system status" card. Each check is a real probe (or states that it is not):
 * the database is pinged, Cloudinary is pinged (cached for a minute so polling the card never hammers it), and
 * push health comes from what the sender last actually did.
 */
@Service
@Slf4j
public class SystemStatusService {

    private static final Duration STORAGE_CACHE = Duration.ofSeconds(60);

    private final DataSource dataSource;
    private final Cloudinary cloudinary;
    private final CloudinaryCleanupTaskRepository cleanupTaskRepository;
    private final PushSender pushSender;
    private final boolean cloudinaryConfigured;

    private volatile StorageProbe lastStorageProbe;

    public SystemStatusService(DataSource dataSource, Cloudinary cloudinary,
                               CloudinaryCleanupTaskRepository cleanupTaskRepository, PushSender pushSender,
                               @Value("${app.cloudinary.api-key:}") String cloudinaryApiKey) {
        this.dataSource = dataSource;
        this.cloudinary = cloudinary;
        this.cleanupTaskRepository = cleanupTaskRepository;
        this.pushSender = pushSender;
        this.cloudinaryConfigured = cloudinaryApiKey != null && !cloudinaryApiKey.isBlank()
                && !"mock-key".equals(cloudinaryApiKey);
    }

    public SystemStatusResponse status() {
        Instant now = Instant.now();
        Component api = new Component("api", "API", Status.UP, null, "Serving requests",
                Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime()));
        Component database = checkDatabase();
        Component storage = checkStorage(now);
        Component notifications = checkNotifications(pushSender.status());
        List<Component> components = List.of(api, database, storage, notifications);
        return new SystemStatusResponse(now, overall(components), components);
    }

    private Component checkDatabase() {
        long start = System.nanoTime();
        try (Connection connection = dataSource.getConnection()) {
            boolean valid = connection.isValid(3);
            long ms = (System.nanoTime() - start) / 1_000_000;
            return valid
                    ? new Component("database", "Database", Status.UP, ms, "Connection pool healthy", null)
                    : new Component("database", "Database", Status.DOWN, ms, "Database did not answer a ping", null);
        } catch (Exception e) {
            log.warn("System status: database check failed: {}", e.getMessage());
            return new Component("database", "Database", Status.DOWN, (System.nanoTime() - start) / 1_000_000,
                    "Cannot reach the database", null);
        }
    }

    private Component checkStorage(Instant now) {
        if (!cloudinaryConfigured) {
            return new Component("storage", "Media storage", Status.UNKNOWN, null,
                    "Cloudinary is not configured in this environment", null);
        }
        StorageProbe probe = lastStorageProbe;
        if (probe == null || Duration.between(probe.at(), now).compareTo(STORAGE_CACHE) > 0) {
            probe = probeCloudinary(now);
            lastStorageProbe = probe;
        }
        if (!probe.reachable()) {
            return new Component("storage", "Media storage", Status.DOWN, probe.latencyMs(),
                    "Cloudinary did not answer", null);
        }
        long stuck = cleanupTaskRepository.countByStatus(CleanupStatus.FAILED);
        if (stuck > 0) {
            return new Component("storage", "Media storage", Status.WARNING, probe.latencyMs(),
                    stuck + " asset cleanup task(s) gave up and need a look", null);
        }
        return new Component("storage", "Media storage", Status.UP, probe.latencyMs(), "Cloudinary reachable", null);
    }

    private StorageProbe probeCloudinary(Instant now) {
        long start = System.nanoTime();
        try {
            cloudinary.api().ping(ObjectUtils.emptyMap());
            return new StorageProbe(now, true, (System.nanoTime() - start) / 1_000_000);
        } catch (Exception e) {
            log.warn("System status: Cloudinary ping failed: {}", e.getMessage());
            return new StorageProbe(now, false, (System.nanoTime() - start) / 1_000_000);
        }
    }

    static Component checkNotifications(PushStatus push) {
        if (!push.enabled()) {
            return new Component("notifications", "Notifications", Status.UNKNOWN, null,
                    "Push delivery is switched off in this environment (in-app alerts still work)", null);
        }
        Instant ok = push.lastSuccessAt();
        Instant failed = push.lastFailureAt();
        if (failed != null && (ok == null || failed.isAfter(ok))) {
            return new Component("notifications", "Notifications", Status.WARNING, null,
                    "The last push attempt failed", null);
        }
        if (ok != null) {
            return new Component("notifications", "Notifications", Status.UP, null,
                    "Last push delivered " + ok, null);
        }
        return new Component("notifications", "Notifications", Status.UNKNOWN, null,
                "No push sent since the server started", null);
    }

    static Status overall(List<Component> components) {
        Status worst = Status.UP;
        for (Component component : components) {
            if (component.status() == Status.DOWN) {
                return Status.DOWN;
            }
            if (component.status() == Status.WARNING) {
                worst = Status.WARNING;
            }
        }
        return worst;
    }

    private record StorageProbe(Instant at, boolean reachable, long latencyMs) {
    }
}
