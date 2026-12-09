-- What the customer app needs to show designs and services from the admin's data instead of hard-coded content.
-- NOTE: V35 follows V34 (portfolio_item_professional_optional); renumber if another branch takes it first.

-- Portfolio items: a curated order, a short badge shown on the image, and the cover's width / height so the
-- app can lay out a masonry grid before the image has loaded.
ALTER TABLE portfolio_items
    ADD COLUMN display_order       INT,
    ADD COLUMN badge               VARCHAR(40),
    ADD COLUMN cover_aspect_ratio  NUMERIC(6, 3);
CREATE INDEX idx_portfolio_items_display_order ON portfolio_items (display_order);

-- Categories: hide one without deleting it, order them, and say how each one is presented. Until now the app
-- hard-coded the icon, blurb, scope, typical jobs and browse group, keyed by category name.
ALTER TABLE categories
    ADD COLUMN active         BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN display_order  INT,
    ADD COLUMN icon           VARCHAR(40),
    ADD COLUMN blurb          VARCHAR(300),
    ADD COLUMN scope          VARCHAR(300),
    ADD COLUMN browse_group   VARCHAR(60);

CREATE TABLE category_typical_jobs (
    category_id BIGINT      NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    sort_order  INT         NOT NULL,
    job         VARCHAR(80) NOT NULL,
    PRIMARY KEY (category_id, sort_order)
);
