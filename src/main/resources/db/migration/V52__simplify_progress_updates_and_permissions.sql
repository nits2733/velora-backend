-- Product simplification: daily reports and the worker directory are removed from the application.
-- Nothing is dropped. The V50 tables (workers, daily_reports, daily_report_attendance, daily_report_media) stay in
-- place, unreferenced by the application, until the owner approves their removal.

-- Customer progress updates become standalone, Admin-authored records instead of being derived from an approved report.
ALTER TABLE customer_updates ALTER COLUMN report_id DROP NOT NULL;
ALTER TABLE customer_updates ADD COLUMN update_date DATE;
UPDATE customer_updates cu SET update_date = dr.report_date FROM daily_reports dr WHERE dr.id = cu.report_id;
UPDATE customer_updates SET update_date = created_at::date WHERE update_date IS NULL;
ALTER TABLE customer_updates ALTER COLUMN update_date SET NOT NULL;

-- Photos are now plain image URLs held on the update itself, so they no longer depend on daily_report_media.
CREATE TABLE progress_update_photos (
    update_id BIGINT       NOT NULL REFERENCES customer_updates (id) ON DELETE CASCADE,
    position  INT          NOT NULL,
    url       VARCHAR(1000) NOT NULL,
    phase     VARCHAR(10)  NOT NULL CHECK (phase IN ('BEFORE', 'AFTER', 'PROGRESS')),
    PRIMARY KEY (update_id, position)
);

-- Carry over the photographs already chosen for existing updates, so published updates keep showing them.
INSERT INTO progress_update_photos (update_id, position, url, phase)
SELECT p.update_id, ROW_NUMBER() OVER (PARTITION BY p.update_id ORDER BY m.id) - 1, m.url, m.phase
FROM customer_update_photos p JOIN daily_report_media m ON m.id = p.media_id;

-- Permissions that no longer guard anything. Only the stored grants are removed (the staff accounts stay).
DELETE FROM staff_permissions WHERE permission IN
    ('MANAGE_WORKFORCE', 'REVIEW_DAILY_REPORTS', 'MANAGE_MATERIALS', 'MANAGE_DESIGN_DOCUMENTS',
     'VERIFY_INSPECTIONS', 'MANAGE_COMPLAINTS', 'RECEIVE_ESCALATIONS', 'MANAGE_CHANGE_ORDERS');
