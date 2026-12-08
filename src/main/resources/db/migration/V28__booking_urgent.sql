-- A customer can flag a time-sensitive request (for example an active leak). It orders the admin queue and flags the
-- request; it promises no response time.
-- NOTE: V28 follows V27 (widen_booking_notes) on this branch; renumber if another branch takes it first.

ALTER TABLE bookings ADD COLUMN urgent BOOLEAN NOT NULL DEFAULT FALSE;
