-- What the admin needs to chase an unanswered quotation:
--  * viewed_at: the first time the customer opened it (set by the app when they fetch it).
--  * last_reminder_at: when an admin last nudged the customer, so reminders can be rate-limited.
-- Sent / accepted / rejected times are NOT stored here: the booking timeline already records each of them.
-- NOTE: V32 follows V31 (customer_admin_tools); renumber if another branch takes it first.

ALTER TABLE quotations
    ADD COLUMN viewed_at        TIMESTAMP WITH TIME ZONE,
    ADD COLUMN last_reminder_at TIMESTAMP WITH TIME ZONE;
