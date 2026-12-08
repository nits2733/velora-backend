-- Push-notification device tokens. Registration only: nothing sends push yet.
-- NOTE: V26 chosen as the next free version after V25; V21 exists only on the Neon database. Confirm no other
-- branch has taken V26 before merging.

CREATE TABLE device_tokens (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token        VARCHAR(300) NOT NULL,
    platform     VARCHAR(10)  NOT NULL,
    created_at   TIMESTAMP    NOT NULL DEFAULT now(),
    last_seen_at TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uq_device_tokens_token UNIQUE (token)
);

CREATE INDEX idx_device_tokens_user ON device_tokens (user_id);
