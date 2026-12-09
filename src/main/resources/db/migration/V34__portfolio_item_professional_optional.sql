-- A portfolio item no longer has to belong to a professional: there are not enough professionals on the platform
-- yet, and some work is a collaboration. The admin can leave the professional off, and add one later.
-- NOTE: V34 follows V33 (portfolio_gallery_tags_status); renumber if another branch takes it first.

ALTER TABLE portfolio_items ALTER COLUMN professional_id DROP NOT NULL;
