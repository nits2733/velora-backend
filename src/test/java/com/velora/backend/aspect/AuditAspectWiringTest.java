package com.velora.backend.aspect;

import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.service.audit.AuditLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

/** {@code @Audited} really produces a row through Spring's proxy - and only when the method returns normally. */
@SpringJUnitConfig(AuditAspectWiringTest.Config.class)
class AuditAspectWiringTest {

    @Configuration
    @EnableAspectJAutoProxy
    static class Config {
        @Bean AuditLogService auditLogService() { return mock(AuditLogService.class); }
        @Bean AuditAspect auditAspect(AuditLogService service) { return new AuditAspect(service); }
        @Bean Target target() { return new Target(); }
    }

    static class Target {
        @Audited(action = AuditAction.BOOKING_ASSIGNED, targetType = "BOOKING", targetIdArg = 0,
                summary = "Assigned professional #{1} to booking GRV-{0}")
        public String assign(Long bookingId, Long professionalId) {
            return "ok";
        }

        @Audited(action = AuditAction.CATEGORY_CREATED, targetType = "CATEGORY", summary = "Created a category")
        public void create() {
            throw new IllegalStateException("boom");
        }
    }

    @Autowired private Target target;
    @Autowired private AuditLogService auditLogService;

    @Test
    void recordsActionTargetAndRenderedSummary() {
        reset(auditLogService);
        assertThat(target.assign(12L, 7L)).isEqualTo("ok");

        verify(auditLogService).record(AuditAction.BOOKING_ASSIGNED, "BOOKING", 12L,
                "Assigned professional #7 to booking GRV-12");
    }

    @Test
    void nothingIsRecordedWhenTheActionFails() {
        reset(auditLogService);
        assertThatThrownBy(() -> target.create()).isInstanceOf(IllegalStateException.class);

        verify(auditLogService, never()).record(any(), any(), any(), any());
    }

    @Test
    void renderToleratesMissingAndNullArguments() {
        assertThat(AuditAspect.render("a {0} b {1} c {5}", new Object[]{null, 3L})).isEqualTo("a - b 3 c -");
    }
}
