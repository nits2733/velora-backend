-- Home offer banner: an admin publishes an offer, the customer app shows the first live one in place of its static
-- "Get started" card. Live = active, started (or no start) and not ended (or no end).
CREATE TABLE offers (
    id              BIGSERIAL PRIMARY KEY,
    eyebrow         VARCHAR(40),
    title           VARCHAR(120) NOT NULL,
    subtitle        VARCHAR(200),
    image_url       VARCHAR(1000),
    image_public_id VARCHAR(500),
    cta_label       VARCHAR(40),
    target_type     VARCHAR(20)  NOT NULL,
    target_value    VARCHAR(100),
    starts_at       TIMESTAMP WITH TIME ZONE,
    ends_at         TIMESTAMP WITH TIME ZONE,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    sort_order      INTEGER      NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
CREATE INDEX idx_offers_order ON offers (sort_order, id);
CREATE INDEX idx_offers_image_public_id ON offers (image_public_id);
