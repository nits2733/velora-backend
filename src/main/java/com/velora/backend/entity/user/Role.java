package com.velora.backend.entity.user;

public enum Role {
    CUSTOMER,
    PROFESSIONAL,
    /** Legacy operations account (the seeded admin). Holds every non-director permission implicitly. */
    ADMIN,
    /** Internal staff member whose abilities come only from the {@link Permission}s granted to the account. */
    STAFF
}
