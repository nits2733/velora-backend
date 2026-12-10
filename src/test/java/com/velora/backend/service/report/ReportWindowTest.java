package com.velora.backend.service.report;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReportWindowTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    @Test
    void thePreviousWindowIsTheSameLengthRightBefore() {
        ReportWindow w = ReportWindow.of(LocalDate.parse("2026-11-10"), LocalDate.parse("2026-12-09"), "Asia/Kolkata", NOW);

        assertThat(w.days()).isEqualTo(30);
        assertThat(w.previousFrom()).isEqualTo(LocalDate.parse("2026-10-11"));
        assertThat(w.previousTo()).isEqualTo(LocalDate.parse("2026-11-09"));
        assertThat(w.start()).isEqualTo(Instant.parse("2026-11-09T18:30:00Z"));
        assertThat(w.end()).isEqualTo(Instant.parse("2026-12-09T18:30:00Z"));          // 'to' is inclusive
        assertThat(w.previousEnd()).isEqualTo(w.start());                               // the windows touch, no gap or overlap
    }

    @Test
    void noDatesMeansTheLast30DaysEndingToday() {
        ReportWindow w = ReportWindow.of(null, null, null, NOW);

        assertThat(w.to()).isEqualTo(LocalDate.parse("2026-12-10"));
        assertThat(w.from()).isEqualTo(LocalDate.parse("2026-11-11"));
        assertThat(w.days()).isEqualTo(30);
    }

    @Test
    void badRangesAreRejected() {
        assertThatThrownBy(() -> ReportWindow.of(LocalDate.parse("2026-12-01"), null, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReportWindow.of(LocalDate.parse("2026-12-05"), LocalDate.parse("2026-12-01"), null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReportWindow.of(LocalDate.parse("2025-01-01"), LocalDate.parse("2026-12-01"), null, NOW))
                .hasMessageContaining("366");
        assertThatThrownBy(() -> ReportWindow.of(null, null, "Mars/Base", NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ReportWindow.of(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), null, NOW).days()).isEqualTo(365);
    }
}
