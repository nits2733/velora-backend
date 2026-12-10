package com.velora.backend.service.settings;

import com.velora.backend.dto.settings.SystemStatusResponse.Component;
import com.velora.backend.dto.settings.SystemStatusResponse.Status;
import com.velora.backend.service.notification.PushStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SystemStatusServiceTest {

    private static Component c(Status s) {
        return new Component("k", "K", s, null, "d", null);
    }

    @Test
    void overallIsTheWorstRealStatusAndUnknownDoesNotCount() {
        assertThat(SystemStatusService.overall(List.of(c(Status.UP), c(Status.UNKNOWN)))).isEqualTo(Status.UP);
        assertThat(SystemStatusService.overall(List.of(c(Status.UP), c(Status.WARNING)))).isEqualTo(Status.WARNING);
        assertThat(SystemStatusService.overall(List.of(c(Status.WARNING), c(Status.DOWN)))).isEqualTo(Status.DOWN);
    }

    @Test
    void pushHealthComesFromWhatTheSenderLastDid() {
        Instant earlier = Instant.parse("2026-12-10T10:00:00Z");
        Instant later = earlier.plusSeconds(60);

        assertThat(SystemStatusService.checkNotifications(new PushStatus(false, null, null)).status()).isEqualTo(Status.UNKNOWN);
        assertThat(SystemStatusService.checkNotifications(new PushStatus(true, null, null)).status()).isEqualTo(Status.UNKNOWN);
        assertThat(SystemStatusService.checkNotifications(new PushStatus(true, earlier, null)).status()).isEqualTo(Status.UP);
        assertThat(SystemStatusService.checkNotifications(new PushStatus(true, earlier, later)).status()).isEqualTo(Status.WARNING);
        assertThat(SystemStatusService.checkNotifications(new PushStatus(true, later, earlier)).status()).isEqualTo(Status.UP);
    }
}
