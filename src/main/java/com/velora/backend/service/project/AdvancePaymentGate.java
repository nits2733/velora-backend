package com.velora.backend.service.project;

import com.velora.backend.entity.project.Project;

/**
 * Whether the agreed initial payment has been received and verified for a project. The payment module is a later
 * milestone: until it exists nothing can satisfy this, so a project starts only through a Director's explicit,
 * recorded exception. The payment milestone supplies the real implementation; callers do not change.
 */
public interface AdvancePaymentGate {
    boolean isSatisfied(Project project);
}
