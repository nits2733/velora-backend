-- Staff accounts and configurable permissions (Grihvasu operating model, FRD 3 and 5.x).
--
-- One kind of internal account (role STAFF) whose abilities come only from the permissions granted to it,
-- so one person can hold several duties (Director, Admin, Supervisor, Technical, Accounts, Customer Support)
-- without separate login types. The legacy ADMIN role stays valid. Customers stay a separate role.
--
-- Independent of the Flyway V21 gap: it touches only `users` and creates one new table, so it is safe on the
-- shared Neon database (which has an applied V21 absent from the repo) and on a fresh database alike.

ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check
    CHECK (role IN ('CUSTOMER', 'PROFESSIONAL', 'ADMIN', 'STAFF'));

-- Permission names are the enum constants of com.velora.backend.entity.user.Permission, stored by name.
CREATE TABLE staff_permissions (
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    permission VARCHAR(60) NOT NULL,
    PRIMARY KEY (user_id, permission)
);
