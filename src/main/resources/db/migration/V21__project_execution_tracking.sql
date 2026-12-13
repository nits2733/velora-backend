-- RECONSTRUCTED migration. The original V21__project_execution_tracking.sql (applied to the
-- shared Neon DB on 2026-09-22, flyway checksum -1737817665) was never committed and could not
-- be recovered from git, target/, logs or disk. This file was rebuilt strictly from a read-only
-- schema diff (pg_dump --schema-only of Neon vs. V1..V20 + V22..V43): the only objects Neon has
-- that the repo does not create are the two tables below, their sequences, indexes, FKs and
-- the phase check. Its checksum will NOT equal the recorded one; do not apply it to Neon
-- without a deliberate `flyway repair` decision (see V21_RECOVERY.md).

CREATE TABLE project_tasks (
    id         BIGSERIAL PRIMARY KEY,
    booking_id BIGINT       NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    title      VARCHAR(200) NOT NULL,
    completed  BOOLEAN      NOT NULL DEFAULT FALSE
);

CREATE INDEX idx_project_tasks_booking_id ON project_tasks (booking_id, id);

CREATE TABLE project_progress_photos (
    id         BIGSERIAL PRIMARY KEY,
    booking_id BIGINT         NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    image_url  VARCHAR(1000)  NOT NULL,
    phase      VARCHAR(20)    NOT NULL,
    created_at TIMESTAMP      NOT NULL DEFAULT now(),
    CONSTRAINT chk_project_progress_photo_phase
        CHECK (lower(phase) IN ('before', 'progress', 'after'))
);

CREATE INDEX idx_project_progress_photos_booking_id ON project_progress_photos (booking_id, created_at);
