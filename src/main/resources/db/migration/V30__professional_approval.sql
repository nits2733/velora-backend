-- New professionals must be approved by an admin before they can be matched to or assigned a booking.
-- Everyone who exists today is already working, so they are grandfathered in as APPROVED; the application
-- creates new sign-ups as PENDING explicitly.
-- NOTE: V30 follows V29 (moodboard_items); renumber if another branch takes it first.

ALTER TABLE professional_profiles
    ADD COLUMN approval_status      VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN approval_note        VARCHAR(300),
    ADD COLUMN approval_reviewed_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX idx_professional_profiles_approval_status ON professional_profiles (approval_status);
