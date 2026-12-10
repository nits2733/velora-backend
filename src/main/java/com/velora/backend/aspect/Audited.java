package com.velora.backend.aspect;

import com.velora.backend.entity.audit.AuditAction;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a service method as an admin action worth keeping in the audit log. Recorded after the method returns
 * normally, and only when the caller is an ADMIN (the same service methods may also be reached by other roles).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Audited {

    AuditAction action();

    /** Free-text target kind shown next to the row, e.g. {@code BOOKING}; empty for none. */
    String targetType() default "";

    /** Index of the method argument holding the target id; -1 when the method has none. */
    int targetIdArg() default -1;

    /** Row text. {@code {n}} is replaced by the n-th method argument (ids only - never pass free text or secrets). */
    String summary();
}
