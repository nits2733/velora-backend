-- Cloudinary asset lifecycle.
--  * image_public_id columns beside every stored image URL, so a replaced / removed / deleted image can be
--    destroyed on Cloudinary. Nullable: legacy images (external URLs, local /files/ paths) simply have none and
--    are never cleaned up.
--  * cloudinary_cleanup_tasks: a transactional outbox. A service enqueues a public id in the same transaction as
--    the change that orphaned it; a scheduler destroys it after commit, retries with backoff, and re-checks that
--    nothing references it any more. public_id is UNIQUE so an asset is queued at most once.

ALTER TABLE categories ADD COLUMN image_public_id VARCHAR(500);
ALTER TABLE portfolio_items ADD COLUMN cover_image_public_id VARCHAR(500);
ALTER TABLE portfolio_item_images ADD COLUMN image_public_id VARCHAR(500);

CREATE INDEX idx_categories_image_public_id ON categories (image_public_id);
CREATE INDEX idx_portfolio_items_cover_public_id ON portfolio_items (cover_image_public_id);
CREATE INDEX idx_portfolio_item_images_public_id ON portfolio_item_images (image_public_id);

-- Backfill, only where the id is safely readable: a Cloudinary delivery URL of an image uploaded by this app,
-- i.e. https://res.cloudinary.com/<cloud>/image/upload/[v123/]velora/<managed folder>/<path>.<ext> with no transformation segment
-- (managed folders: portfolio, categories, category, portfolio-covers, portfolio-gallery, pro-portfolio - never avatars etc.).
-- Anything else (other hosts, local /files/ paths, transformed URLs) is left NULL on purpose.
UPDATE categories
   SET image_public_id = substring(image_url from '^https://res\.cloudinary\.com/[^/]+/image/upload/(?:v[0-9]+/)?(velora/(?:portfolio|categories|category|portfolio-covers|portfolio-gallery|pro-portfolio)/[A-Za-z0-9_/-]+)\.[A-Za-z0-9]+$')
 WHERE image_url IS NOT NULL;

UPDATE portfolio_items
   SET cover_image_public_id = substring(cover_image_url from '^https://res\.cloudinary\.com/[^/]+/image/upload/(?:v[0-9]+/)?(velora/(?:portfolio|categories|category|portfolio-covers|portfolio-gallery|pro-portfolio)/[A-Za-z0-9_/-]+)\.[A-Za-z0-9]+$')
 WHERE cover_image_url IS NOT NULL;

UPDATE portfolio_item_images
   SET image_public_id = substring(image_url from '^https://res\.cloudinary\.com/[^/]+/image/upload/(?:v[0-9]+/)?(velora/(?:portfolio|categories|category|portfolio-covers|portfolio-gallery|pro-portfolio)/[A-Za-z0-9_/-]+)\.[A-Za-z0-9]+$');

CREATE TABLE cloudinary_cleanup_tasks (
    id              BIGSERIAL PRIMARY KEY,
    public_id       VARCHAR(500) NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attempts        INT          NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    last_error      VARCHAR(500),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_cloudinary_cleanup_public_id UNIQUE (public_id)
);
CREATE INDEX idx_cloudinary_cleanup_due ON cloudinary_cleanup_tasks (status, next_attempt_at);
