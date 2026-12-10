package com.velora.backend.service.notification;

import java.util.List;
import java.util.Map;

/** Delivers a push message to a set of device tokens. */
public interface PushSender {

    /**
     * Never throws for a delivery problem - push is best-effort and must not break the
     * action that triggered it.
     *
     * @return tokens the provider reported as permanently dead (app uninstalled, token revoked)
     */
    List<String> send(List<String> tokens, String title, String body, Map<String, Object> data);

    /** Recent delivery health, for the admin system-status card. Senders that do not track it report unknown. */
    default PushStatus status() {
        return PushStatus.unknown();
    }

}
