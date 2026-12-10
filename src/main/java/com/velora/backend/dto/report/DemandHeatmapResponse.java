package com.velora.backend.dto.report;

import java.util.List;

/** Requests created in the window by weekday (Monday first) and hour of day, in the requested zone. */
public record DemandHeatmapResponse(long total, long max, List<Row> rows) {

    /** {@code hours} always has 24 entries, hour 0 first. */
    public record Row(String weekday, List<Long> hours) {
    }
}
