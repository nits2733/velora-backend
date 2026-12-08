-- A customer's saved design choices (materials, palette picks, designs), grouped into named moodboards.
-- One row per saved item. moodboard_key is free text so a customer can later keep several boards for one style.
-- NOTE: V29 follows V28 on this branch; renumber if another branch takes it first.

CREATE TABLE moodboard_items (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    moodboard_key VARCHAR(60)  NOT NULL,
    item_key      VARCHAR(120) NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uq_moodboard_items UNIQUE (user_id, moodboard_key, item_key)
);

CREATE INDEX idx_moodboard_items_user ON moodboard_items (user_id);
