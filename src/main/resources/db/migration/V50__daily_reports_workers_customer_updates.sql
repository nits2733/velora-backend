-- Workforce records, supervisor daily reports (internal), Admin review, and the separate customer-facing update.
-- Workers are records only: they have no login. A supervisor records their attendance and activity on their behalf.

CREATE TABLE workers (
    id          BIGSERIAL PRIMARY KEY,
    full_name   VARCHAR(150) NOT NULL,
    worker_type VARCHAR(12)  NOT NULL CHECK (worker_type IN ('EMPLOYEE', 'CONTRACTOR')),
    trade       VARCHAR(80)  NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by  BIGINT       NOT NULL REFERENCES users (id),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_workers_active ON workers (active, full_name);

-- One internal report per project per day. Any assigned supervisor may file/complete it; submitted_by records who did.
CREATE TABLE daily_reports (
    id                    BIGSERIAL PRIMARY KEY,
    project_id            BIGINT      NOT NULL REFERENCES projects (id),
    report_date           DATE        NOT NULL,
    status                VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED'
                          CHECK (status IN ('SUBMITTED', 'CORRECTION_REQUESTED', 'APPROVED')),
    todays_work           TEXT        NOT NULL,
    completion_percent    SMALLINT CHECK (completion_percent BETWEEN 0 AND 100),
    completion_note       VARCHAR(500),
    pending_work          TEXT,
    material_requirements TEXT,
    material_shortages    TEXT,
    issues                TEXT,
    next_day_plan         TEXT,
    cleanliness_note      VARCHAR(1000),
    safety_note           VARCHAR(1000),
    material_quality_note VARCHAR(1000),
    submitted_by          BIGINT      NOT NULL REFERENCES users (id),
    submitted_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_edited_by        BIGINT      NOT NULL REFERENCES users (id),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reviewed_by           BIGINT REFERENCES users (id),
    reviewed_at           TIMESTAMPTZ,
    review_note           VARCHAR(1000),
    CONSTRAINT uq_daily_report_day UNIQUE (project_id, report_date),
    CONSTRAINT chk_report_review CHECK (
        (status = 'SUBMITTED' AND reviewed_by IS NULL AND reviewed_at IS NULL)
        OR (status <> 'SUBMITTED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL))
);
CREATE INDEX idx_daily_reports_status ON daily_reports (status, report_date DESC);

CREATE TABLE daily_report_attendance (
    id        BIGSERIAL PRIMARY KEY,
    report_id BIGINT      NOT NULL REFERENCES daily_reports (id) ON DELETE CASCADE,
    worker_id BIGINT      NOT NULL REFERENCES workers (id),
    status    VARCHAR(10) NOT NULL CHECK (status IN ('PRESENT', 'HALF_DAY', 'ABSENT')),
    activity  VARCHAR(500),
    CONSTRAINT uq_report_worker UNIQUE (report_id, worker_id)
);

-- VIDEO is allowed by the schema for later; the service refuses it until video upload is verifiable (images only today).
CREATE TABLE daily_report_media (
    id          BIGSERIAL PRIMARY KEY,
    report_id   BIGINT        NOT NULL REFERENCES daily_reports (id) ON DELETE CASCADE,
    media_type  VARCHAR(10)   NOT NULL CHECK (media_type IN ('PHOTO', 'VIDEO')),
    phase       VARCHAR(10)   NOT NULL DEFAULT 'PROGRESS' CHECK (phase IN ('BEFORE', 'AFTER', 'PROGRESS')),
    url         VARCHAR(1000) NOT NULL,
    caption     VARCHAR(300),
    uploaded_by BIGINT        NOT NULL REFERENCES users (id),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_report_media_report ON daily_report_media (report_id);

-- What the customer sees: written separately by Admin from an APPROVED report; never the report itself.
CREATE TABLE customer_updates (
    id             BIGSERIAL PRIMARY KEY,
    project_id     BIGINT       NOT NULL REFERENCES projects (id),
    report_id      BIGINT       NOT NULL UNIQUE REFERENCES daily_reports (id),
    summary        VARCHAR(2000) NOT NULL,
    progress_label VARCHAR(60),
    status         VARCHAR(10)  NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'PUBLISHED', 'WITHDRAWN')),
    created_by     BIGINT       NOT NULL REFERENCES users (id),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    published_by   BIGINT REFERENCES users (id),
    published_at   TIMESTAMPTZ,
    CONSTRAINT chk_update_published CHECK (
        (status = 'DRAFT' AND published_at IS NULL)
        OR (status <> 'DRAFT' AND published_by IS NOT NULL AND published_at IS NOT NULL))
);
CREATE INDEX idx_customer_updates_project ON customer_updates (project_id, status);

CREATE TABLE customer_update_photos (
    update_id BIGINT NOT NULL REFERENCES customer_updates (id) ON DELETE CASCADE,
    media_id  BIGINT NOT NULL REFERENCES daily_report_media (id),
    PRIMARY KEY (update_id, media_id)
);
