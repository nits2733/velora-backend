package com.velora.backend.dto.booking;

import java.time.LocalDate;

/** One calendar day of booking activity: requests that arrived, and requests that ended that day. */
public record DailyRequestStats(
        LocalDate date,
        long created,
        long completed,
        long cancelled
) {
}
