package com.velora.backend.entity.user;

/** Whether an account may sign in and use the API. Suspension is an admin decision and is reversible. */
public enum AccountStatus {
    ACTIVE,
    SUSPENDED
}
