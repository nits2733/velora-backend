package com.velora.backend.service.audit;

import com.velora.backend.dto.settings.AuditLogResponse;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.audit.AuditLogEntry;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.audit.AuditLogRepository;
import com.velora.backend.repository.audit.AuditLogSpecifications;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private static final int SUMMARY_MAX = 300;

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    /**
     * Writes one row for the signed-in admin. Joins the caller's transaction when there is one. Does nothing when
     * nobody is signed in or the caller is not an ADMIN, so the same service method can serve several roles.
     */
    @Transactional
    public void record(AuditAction action, String targetType, Long targetId, String summary) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)
                || principal.getRole() != Role.ADMIN) {
            return;
        }
        String actorName = userRepository.findById(principal.getId()).map(User::getFullName)
                .orElse(principal.getUsername());
        String text = summary.length() > SUMMARY_MAX ? summary.substring(0, SUMMARY_MAX - 1) + "…" : summary;
        auditLogRepository.save(AuditLogEntry.builder()
                .actorId(principal.getId())
                .actorName(actorName)
                .action(action)
                .summary(text)
                .targetType(targetType)
                .targetId(targetId)
                .build());
    }

    /** {@code from}/{@code to} are calendar days in {@code zone}, both inclusive. */
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> list(AuditAction action, Long actorId, LocalDate from, LocalDate to,
                                               String zone, Pageable pageable) {
        ZoneId zoneId = parseZone(zone);
        Instant start = from == null ? null : from.atStartOfDay(zoneId).toInstant();
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay(zoneId).toInstant();
        if (start != null && end != null && !start.isBefore(end)) {
            throw new IllegalArgumentException("'from' must not be after 'to'");
        }
        Specification<AuditLogEntry> spec = Specification
                .where(AuditLogSpecifications.ofAction(action))
                .and(AuditLogSpecifications.byActor(actorId))
                .and(AuditLogSpecifications.createdBetween(start, end));
        Page<AuditLogEntry> page = auditLogRepository.findAll(spec, pageable);
        return PageResponse.from(page.map(AuditLogService::toResponse));
    }

    public List<AuditLogResponse.ActionOption> actions() {
        return Arrays.stream(AuditAction.values())
                .map(a -> new AuditLogResponse.ActionOption(a.name(), a.getLabel()))
                .toList();
    }

    private static AuditLogResponse toResponse(AuditLogEntry e) {
        return new AuditLogResponse(e.getId(), e.getActorId(), e.getActorName(), e.getAction(),
                e.getAction().getLabel(), e.getSummary(), e.getTargetType(), e.getTargetId(), e.getCreatedAt());
    }

    private static ZoneId parseZone(String zone) {
        try {
            return zone == null || zone.isBlank() ? ZoneId.of("UTC") : ZoneId.of(zone.trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + zone);
        }
    }
}
