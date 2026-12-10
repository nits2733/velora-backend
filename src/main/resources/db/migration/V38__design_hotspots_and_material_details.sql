-- Richer design detail for the customer app: numbered pins on the cover photo and a material & finish inspector.
-- Both describe a specific photo, so they are entered by the admin with the design. Ordered child tables, like
-- portfolio_item_images / portfolio_item_style_tags (the position in the list is the pin number / chip order).

CREATE TABLE portfolio_item_hotspots (
    id                BIGSERIAL PRIMARY KEY,
    portfolio_item_id BIGINT        NOT NULL REFERENCES portfolio_items (id) ON DELETE CASCADE,
    x                 NUMERIC(5, 4) NOT NULL CHECK (x >= 0 AND x <= 1),  -- fraction of the cover's width, from the left
    y                 NUMERIC(5, 4) NOT NULL CHECK (y >= 0 AND y <= 1),  -- fraction of the cover's height, from the top
    title             VARCHAR(60)   NOT NULL,
    body              VARCHAR(240),
    sort_order        INT           NOT NULL DEFAULT 0
);
CREATE INDEX idx_portfolio_item_hotspots_item ON portfolio_item_hotspots (portfolio_item_id);

CREATE TABLE portfolio_item_material_details (
    id                BIGSERIAL PRIMARY KEY,
    portfolio_item_id BIGINT       NOT NULL REFERENCES portfolio_items (id) ON DELETE CASCADE,
    name              VARCHAR(100) NOT NULL,
    finish            VARCHAR(60),
    description       VARCHAR(300),
    suitability       VARCHAR(150),
    alternative       VARCHAR(150),
    sort_order        INT          NOT NULL DEFAULT 0
);
CREATE INDEX idx_portfolio_item_material_details_item ON portfolio_item_material_details (portfolio_item_id);
