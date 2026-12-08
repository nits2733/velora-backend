-- The customer app now sends a structured project brief (rooms, materials, property details) in notes,
-- which can exceed the old 1000-character limit.
-- NOTE: V27 follows V26 (device_tokens) on feat/push-device-tokens; renumber if another branch takes it first.

ALTER TABLE bookings ALTER COLUMN notes TYPE VARCHAR(4000);
