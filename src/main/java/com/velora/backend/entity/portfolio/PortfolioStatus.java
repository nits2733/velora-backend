package com.velora.backend.entity.portfolio;

/**
 * ACTIVE items are finished showcase work and count as evidence when matching professionals to bookings.
 * DRAFT items are works in progress: kept, editable, and ignored by matching.
 */
public enum PortfolioStatus {
    ACTIVE,
    DRAFT
}
