package com.velora.backend.dto.user;

/**
 * The single label the admin list shows for a customer. SUSPENDED outranks FLAGGED, which outranks ACTIVE:
 * a suspended customer who is also flagged reads as suspended.
 */
public enum CustomerStatus {
    ACTIVE,
    FLAGGED,
    SUSPENDED
}
