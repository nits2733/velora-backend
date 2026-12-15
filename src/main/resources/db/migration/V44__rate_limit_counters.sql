-- Shared, atomic rate-limit counters. One row per (scope, identifier, window): the window index is part of
-- the key, so an expired window is simply never touched again and is swept by a scheduled delete.
-- Postgres is the only infrastructure every backend instance already shares, so the counters live here
-- instead of in per-instance memory (which a second instance or a restart would silently reset).
CREATE TABLE rate_limit_counters (
    bucket_key VARCHAR(255) PRIMARY KEY,
    hits       INTEGER                  NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_rate_limit_counters_expires_at ON rate_limit_counters (expires_at);
