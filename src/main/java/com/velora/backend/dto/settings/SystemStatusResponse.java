package com.velora.backend.dto.settings;

import java.time.Instant;
import java.util.List;

/** One snapshot of the platform's moving parts. There is deliberately no uptime percentage: nothing records history. */
public record SystemStatusResponse(
        Instant checkedAt,
        /** Worst component status (UNKNOWN does not count against the platform). */
        Status overall,
        List<Component> components
) {
    public enum Status { UP, WARNING, DOWN, UNKNOWN }

    /**
     * @param key        api | database | storage | notifications
     * @param latencyMs  how long the check took; null when nothing was probed
     * @param detail     short human explanation, always safe to show
     * @param since      api only: when this server process started
     */
    public record Component(String key, String name, Status status, Long latencyMs, String detail, Instant since) {
    }
}
