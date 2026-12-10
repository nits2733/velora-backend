package com.velora.backend.repository.audit;

import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.audit.AuditLogEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
class AuditLogQueriesJpaTest {

    @Autowired private AuditLogRepository repository;

    @BeforeEach
    void seed() {
        repository.save(row(1L, AuditAction.BOOKING_ASSIGNED, "2026-12-01T10:00:00Z"));
        repository.save(row(1L, AuditAction.BOOKING_CANCELLED, "2026-12-05T10:00:00Z"));
        repository.save(row(2L, AuditAction.BOOKING_CANCELLED, "2026-12-09T10:00:00Z"));
    }

    private static AuditLogEntry row(Long actor, AuditAction action, String at) {
        return AuditLogEntry.builder().actorId(actor).actorName("A" + actor).action(action).summary("s")
                .createdAt(Instant.parse(at)).build();
    }

    @Test
    void filtersByActionActorAndHalfOpenWindow() {
        assertThat(repository.findAll(Specification.where(AuditLogSpecifications.ofAction(AuditAction.BOOKING_CANCELLED)))).hasSize(2);
        assertThat(repository.findAll(Specification.where(AuditLogSpecifications.byActor(2L)))).hasSize(1);
        assertThat(repository.findAll(AuditLogSpecifications.createdBetween(
                Instant.parse("2026-12-05T10:00:00Z"), Instant.parse("2026-12-09T10:00:00Z")))).hasSize(1);
        assertThat(repository.findAll(AuditLogSpecifications.createdBetween(Instant.parse("2026-12-05T10:00:00Z"), null))).hasSize(2);
        assertThat(repository.findAll(AuditLogSpecifications.createdBetween(null, null))).hasSize(3);
    }

    @Test
    void newestFirstOrdering() {
        assertThat(repository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).get(0).getActorId()).isEqualTo(2L);
    }
}
