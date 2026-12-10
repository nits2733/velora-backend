-- Admin Settings page.
-- Last sign-in and password-change time, shown on the profile card / security tab.
ALTER TABLE users ADD COLUMN last_login_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE users ADD COLUMN password_changed_at TIMESTAMP WITH TIME ZONE;

-- Optional per-admin attributes (satellite of users): display-only title/location and the two real alert toggles.
CREATE TABLE admin_settings (
    user_id                     BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    admin_title                 VARCHAR(80),
    location                    VARCHAR(100),
    notify_sla_alerts           BOOLEAN NOT NULL DEFAULT TRUE,
    notify_professional_signups BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at                  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Who did what in the admin panel. History starts at deploy: only instrumented actions are ever written.
CREATE TABLE admin_audit_log (
    id          BIGSERIAL PRIMARY KEY,
    actor_id    BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    actor_name  VARCHAR(150) NOT NULL,
    action      VARCHAR(40)  NOT NULL,
    summary     VARCHAR(300) NOT NULL,
    target_type VARCHAR(30),
    target_id   BIGINT,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
CREATE INDEX idx_admin_audit_log_created ON admin_audit_log (created_at);
CREATE INDEX idx_admin_audit_log_action ON admin_audit_log (action, created_at);
CREATE INDEX idx_admin_audit_log_actor ON admin_audit_log (actor_id, created_at);

-- Set once the "urgent request is overdue" alert went out, so the sweeper never alerts twice for one booking.
ALTER TABLE bookings ADD COLUMN sla_alert_sent_at TIMESTAMP WITH TIME ZONE;
