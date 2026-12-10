package com.velora.backend.service.notification;

import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Sends through Expo's push service (exp.host), which fans out to FCM and APNs. Matches the
 * React Native apps, whose device tokens are Expo push tokens.
 */
@Service
@Slf4j
public class ExpoPushSender implements PushSender {

    /** Expo accepts at most 100 messages per request. */
    private static final int BATCH_SIZE = 100;

    private final RestClient restClient;
    private final boolean enabled;
    private volatile Instant lastSuccessAt;
    private volatile Instant lastFailureAt;

    public ExpoPushSender(@Qualifier("expoPushRestClient") RestClient expoPushRestClient,
                          @Value("${app.push.enabled:true}") boolean enabled) {
        this.restClient = expoPushRestClient;
        this.enabled = enabled;
    }

    @Override
    public List<String> send(List<String> tokens, String title, String body, Map<String, Object> data) {
        List<String> dead = new ArrayList<>();
        if (!enabled || tokens.isEmpty()) {
            return dead;
        }
        for (int from = 0; from < tokens.size(); from += BATCH_SIZE) {
            List<String> batch = tokens.subList(from, Math.min(from + BATCH_SIZE, tokens.size()));
            try {
                dead.addAll(sendBatch(batch, title, body, data));
                lastSuccessAt = Instant.now();
            } catch (Exception e) {
                lastFailureAt = Instant.now();
                log.warn("Push batch of {} failed: {}", batch.size(), e.getMessage());
            }
        }
        return dead;
    }

    @Override
    public PushStatus status() {
        return new PushStatus(enabled, lastSuccessAt, lastFailureAt);
    }

    @SuppressWarnings("unchecked")
    private List<String> sendBatch(
List<String> batch, String title, String body, Map<String, Object> data) {
        List<Map<String, Object>> messages = batch.stream()
                .<Map<String, Object>>map(token -> Map.of(
                        "to", token,
                        "title", title,
                        "body", body,
                        "data", data,
                        "sound", "default"))
                .toList();

        Map<String, Object> response = restClient.post()
                .uri("/push/send")
                .body(messages)
                .retrieve()
                .body(Map.class);

        List<String> dead = new ArrayList<>();
        Object tickets = response == null ? null : response.get("data");
        if (!(tickets instanceof List<?> list)) {
            return dead;
        }
        // Tickets come back in request order, one per message.
        for (int i = 0; i < list.size() && i < batch.size(); i++) {
            if (list.get(i) instanceof Map<?, ?> ticket && "error".equals(ticket.get("status"))) {
                Object details = ticket.get("details");
                if (details instanceof Map<?, ?> d && "DeviceNotRegistered".equals(d.get("error"))) {
                    dead.add(batch.get(i));
                } else {
                    log.warn("Push rejected for one device: {}", ticket.get("message"));
                }
            }
        }
        return dead;
    }
}
