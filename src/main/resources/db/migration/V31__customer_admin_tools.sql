-- Admin-side tools for customers: suspend an account, flag it for review, and keep an internal note.
-- NOTE: V31 follows V30 (professional_approval); renumber if another branch takes it first.

-- Suspension has to be checked on every authenticated request, so it lives on the user row itself, which is
-- already loaded for each request. Everything else about a customer's admin record is a satellite table.
ALTER TABLE users ADD COLUMN account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';

CREATE TABLE customer_admin_profiles (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT        NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    flagged           BOOLEAN       NOT NULL DEFAULT FALSE,
    flag_reason       VARCHAR(300),
    flagged_at        TIMESTAMP WITH TIME ZONE,
    suspension_reason VARCHAR(300),
    suspended_at      TIMESTAMP WITH TIME ZONE,
    note              TEXT,
    note_updated_at   TIMESTAMP WITH TIME ZONE,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_customer_admin_profiles_flagged ON customer_admin_profiles (flagged) WHERE flagged;
