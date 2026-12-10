package com.velora.backend.service.settings;

import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.audit.AuditLogEntry;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.audit.AuditLogRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock private AuditLogRepository auditLogRepository;
    @Mock private UserRepository userRepository;
    private AuditLogService service;

    @BeforeEach
    void setUp() {
        service = new AuditLogService(auditLogRepository, userRepository);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void signIn(Long id, Role role) {
        UserPrincipal principal = new UserPrincipal(id, "x@velora.com", "hash", role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    void anAdminActionIsRecordedWithTheActorsName() {
        signIn(1L, Role.ADMIN);
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).fullName("Asha Admin").build()));

        service.record(AuditAction.BOOKING_CANCELLED, "BOOKING", 9L, "Cancelled booking GRV-9");

        ArgumentCaptor<AuditLogEntry> saved = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditLogRepository).save(saved.capture());
        assertThat(saved.getValue().getActorId()).isEqualTo(1L);
        assertThat(saved.getValue().getActorName()).isEqualTo("Asha Admin");
        assertThat(saved.getValue().getAction()).isEqualTo(AuditAction.BOOKING_CANCELLED);
        assertThat(saved.getValue().getTargetId()).isEqualTo(9L);
    }

    @Test
    void nonAdminsAndAnonymousCallersAreNeverRecorded() {
        service.record(AuditAction.PASSWORD_CHANGED, "USER", 2L, "x");
        signIn(2L, Role.CUSTOMER);
        service.record(AuditAction.PASSWORD_CHANGED, "USER", 2L, "x");

        verify(auditLogRepository, never()).save(any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void aLongSummaryIsTruncatedToTheColumnSize() {
        signIn(1L, Role.ADMIN);
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        service.record(AuditAction.PROFILE_UPDATED, null, null, "x".repeat(500));

        ArgumentCaptor<AuditLogEntry> saved = ArgumentCaptor.forClass(AuditLogEntry.class);
        verify(auditLogRepository).save(saved.capture());
        assertThat(saved.getValue().getSummary()).hasSize(300).endsWith("…");
        assertThat(saved.getValue().getActorName()).isEqualTo("x@velora.com");
    }

    @Test
    void listRejectsABackwardsRangeAndAnUnknownZone() {
        assertThatThrownBy(() -> service.list(null, null, LocalDate.parse("2026-12-10"), LocalDate.parse("2026-12-01"),
                null, PageRequest.of(0, 10))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(null, null, null, null, "Mars/Base", PageRequest.of(0, 10)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void everyActionHasALabelInTheFilterList() {
        assertThat(service.actions()).hasSize(AuditAction.values().length)
                .allSatisfy(o -> assertThat(o.label()).isNotBlank());
    }
}
