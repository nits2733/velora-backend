-- Richer portfolio items for the admin Portfolio Manager:
--  * status (ACTIVE / DRAFT): a draft is work in progress, kept out of matching.
--  * several ordered images (the first is the cover) and several style tags, instead of one of each.
--  * project facts on the interior-design satellite: area, duration, room size, budget range, materials.
-- cover_image_url and interior_design_details.style_tag stay and always mirror the first image / first tag,
-- so existing clients (and the matching rules, which read style_tag) keep working unchanged.
-- NOTE: V33 follows V32 (quotation_tracking); renumber if another branch takes it first.

ALTER TABLE portfolio_items ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
CREATE INDEX idx_portfolio_items_status ON portfolio_items (status);

CREATE TABLE portfolio_item_images (
    id                BIGSERIAL PRIMARY KEY,
    portfolio_item_id BIGINT       NOT NULL REFERENCES portfolio_items (id) ON DELETE CASCADE,
    image_url         VARCHAR(1000) NOT NULL,
    sort_order        INT          NOT NULL DEFAULT 0
);
CREATE INDEX idx_portfolio_item_images_item ON portfolio_item_images (portfolio_item_id);

CREATE TABLE portfolio_item_style_tags (
    id                BIGSERIAL PRIMARY KEY,
    portfolio_item_id BIGINT       NOT NULL REFERENCES portfolio_items (id) ON DELETE CASCADE,
    tag               VARCHAR(100) NOT NULL,
    sort_order        INT          NOT NULL DEFAULT 0
);
CREATE INDEX idx_portfolio_item_style_tags_item ON portfolio_item_style_tags (portfolio_item_id);
CREATE INDEX idx_portfolio_item_style_tags_tag ON portfolio_item_style_tags (lower(tag));

-- Existing items: their cover becomes image #1 and their single style becomes tag #1.
INSERT INTO portfolio_item_images (portfolio_item_id, image_url, sort_order)
SELECT id, cover_image_url, 0 FROM portfolio_items WHERE cover_image_url IS NOT NULL AND cover_image_url <> '';

INSERT INTO portfolio_item_style_tags (portfolio_item_id, tag, sort_order)
SELECT portfolio_item_id, style_tag, 0 FROM interior_design_details WHERE style_tag IS NOT NULL AND style_tag <> '';

ALTER TABLE interior_design_details
    ADD COLUMN area_sqft        NUMERIC(10, 2),
    ADD COLUMN project_duration VARCHAR(60),
    ADD COLUMN room_size        VARCHAR(60),
    ADD COLUMN budget_min       NUMERIC(12, 2),
    ADD COLUMN budget_max       NUMERIC(12, 2),
    ADD COLUMN materials        VARCHAR(2000);
