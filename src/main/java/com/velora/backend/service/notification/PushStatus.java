package com.velora.backend.service.notification;

import java.time.Instant;

/** What the push provider last did, for the admin system-status card. Null instants mean "never since start". */
public record PushStatus(boolean enabled, Instant lastSuccessAt, Instant lastFailureAt) {

    public static PushStatus unknown() {
        return new PushStatus(true, null, null);
    }
}
