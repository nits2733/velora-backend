-- Vision Studio (AI room transformation) was removed from the product. Its table held customers' room-photo
-- URLs and free-text prompts, so it is dropped rather than left orphaned. Irreversible: the rows are deleted.
-- Indexes and the FK to users go with the table. No other table references vision_jobs.
DROP TABLE IF EXISTS vision_jobs;
