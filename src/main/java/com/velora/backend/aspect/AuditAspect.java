package com.velora.backend.aspect;

import com.velora.backend.service.audit.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns {@link Audited} into an audit-log row. A failed write is logged, never allowed to undo the action. */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditAspect {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    private final AuditLogService auditLogService;

    @AfterReturning("@annotation(audited)")
    public void record(JoinPoint joinPoint, Audited audited) {
        try {
            Object[] args = joinPoint.getArgs();
            Long targetId = null;
            if (audited.targetIdArg() >= 0 && audited.targetIdArg() < args.length
                    && args[audited.targetIdArg()] instanceof Long id) {
                targetId = id;
            }
            auditLogService.record(audited.action(), audited.targetType().isEmpty() ? null : audited.targetType(),
                    targetId, render(audited.summary(), args));
        } catch (RuntimeException e) {
            log.warn("Audit log write failed for {}: {}", audited.action(), e.getMessage());
        }
    }

    static String render(String template, Object[] args) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            int index = Integer.parseInt(matcher.group(1));
            String value = index < args.length && args[index] != null ? String.valueOf(args[index]) : "-";
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
