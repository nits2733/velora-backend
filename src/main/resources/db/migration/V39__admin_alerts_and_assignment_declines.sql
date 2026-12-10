-- Admin Notifications page. A professional never accepts or rejects work themselves; when an admin assigns one and
-- they turn it down (usually by phone), the admin records it here. Admin-only: nothing in this table is shown to the
-- customer or the professional.
CREATE TABLE booking_assignment_declines (
    id               BIGSERIAL PRIMARY KEY,
    booking_id       BIGINT       NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    professional_id  BIGINT       NOT NULL REFERENCES users (id),
    recorded_by_id   BIGINT       NOT NULL REFERENCES users (id),
    reason           VARCHAR(500) NOT NULL,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
CREATE INDEX idx_booking_assignment_declines_booking ON booking_assignment_declines (booking_id, created_at);

-- The reason shown on an "assignment declined" alert (null for every other type).
ALTER TABLE notifications ADD COLUMN decline_reason VARCHAR(500);

-- Feed filters by type for one recipient, newest first.
CREATE INDEX idx_notifications_recipient_type ON notifications (recipient_id, type, created_at);
