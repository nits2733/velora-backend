package com.velora.backend.entity.project;

/**
 * Execution track only. The enquiry, quotation and (later) payment tracks have their own states.
 * Completion and closure arrive with the inspection and closure milestone, so they are deliberately absent here.
 */
public enum ProjectStatus {
    /** Created from an accepted quotation; not yet allowed to start work. */
    SETUP,
    IN_PROGRESS,
    ON_HOLD,
    CANCELLED;

    public boolean isLive() {
        return this != CANCELLED;
    }
}
