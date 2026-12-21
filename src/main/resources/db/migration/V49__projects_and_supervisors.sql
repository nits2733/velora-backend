-- Projects created by Admin from an ACCEPTED quotation, with supervisor assignment, history and a planning timeline.
-- The project's execution status is its own track (the enquiry, quotation and - later - payment tracks keep their own).
-- Table names deliberately avoid project_tasks / project_progress_photos (orphan names from the deferred V21).

-- One row. The year-and-number pair is locked (SELECT ... FOR UPDATE) when a code is issued, so two requests can
-- never get the same number, and the number restarts at 1 when the calendar year changes.
CREATE TABLE project_code_counter (
    id          SMALLINT PRIMARY KEY CHECK (id = 1),
    year        INTEGER NOT NULL,
    last_number INTEGER NOT NULL CHECK (last_number >= 0)
);
INSERT INTO project_code_counter (id, year, last_number) VALUES (1, EXTRACT(YEAR FROM NOW())::INTEGER, 0);

CREATE TABLE projects (
    id                       BIGSERIAL PRIMARY KEY,
    project_code             VARCHAR(30)  NOT NULL UNIQUE,
    -- Exactly one project per enquiry and per accepted quotation: repeated or concurrent conversion cannot duplicate.
    booking_id               BIGINT       NOT NULL UNIQUE REFERENCES bookings (id),
    quotation_id             BIGINT       NOT NULL UNIQUE REFERENCES quotations (id),
    -- The quotation revision that was accepted. An accepted quotation is never edited, so this stays the commercial basis.
    quotation_revision       INTEGER      NOT NULL CHECK (quotation_revision >= 1),
    description              TEXT,
    status                   VARCHAR(20)  NOT NULL DEFAULT 'SETUP'
                             CHECK (status IN ('SETUP', 'IN_PROGRESS', 'ON_HOLD', 'CANCELLED')),
    planned_start_date       DATE,
    planned_end_date         DATE,
    -- Director-level exception to the initial-payment condition (the payment module does not exist yet).
    advance_exception_reason VARCHAR(500),
    advance_exception_by     BIGINT REFERENCES users (id),
    advance_exception_at     TIMESTAMPTZ,
    created_by               BIGINT       NOT NULL REFERENCES users (id),
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_project_dates CHECK (planned_start_date IS NULL OR planned_end_date IS NULL OR planned_end_date >= planned_start_date),
    CONSTRAINT chk_project_exception CHECK (
        (advance_exception_reason IS NULL AND advance_exception_by IS NULL AND advance_exception_at IS NULL)
        OR (advance_exception_reason IS NOT NULL AND advance_exception_by IS NOT NULL AND advance_exception_at IS NOT NULL))
);
CREATE INDEX idx_projects_status ON projects (status);

-- Supervisor assignments with history: ending an assignment sets ended_at, the row is kept.
CREATE TABLE project_supervisors (
    id          BIGSERIAL PRIMARY KEY,
    project_id  BIGINT      NOT NULL REFERENCES projects (id),
    user_id     BIGINT      NOT NULL REFERENCES users (id),
    role        VARCHAR(10) NOT NULL CHECK (role IN ('PRIMARY', 'ADDITIONAL')),
    assigned_by BIGINT      NOT NULL REFERENCES users (id),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ended_at    TIMESTAMPTZ,
    ended_by    BIGINT REFERENCES users (id),
    end_reason  VARCHAR(300),
    CONSTRAINT chk_supervisor_end CHECK (ended_at IS NULL OR ended_at >= assigned_at)
);
-- Exactly one active primary per project, and a person is active on a project at most once.
CREATE UNIQUE INDEX uq_project_active_primary ON project_supervisors (project_id) WHERE role = 'PRIMARY' AND ended_at IS NULL;
CREATE UNIQUE INDEX uq_project_active_supervisor ON project_supervisors (project_id, user_id) WHERE ended_at IS NULL;
CREATE INDEX idx_project_supervisors_user_active ON project_supervisors (user_id) WHERE ended_at IS NULL;

CREATE TABLE project_events (
    id         BIGSERIAL PRIMARY KEY,
    project_id BIGINT       NOT NULL REFERENCES projects (id),
    event_type VARCHAR(40)  NOT NULL,
    actor_id   BIGINT REFERENCES users (id),
    note       VARCHAR(1000),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_project_events_project ON project_events (project_id, created_at);

-- Planning tasks: a deadline and a responsible supervisor. Execution detail (daily reports etc.) comes later.
CREATE TABLE project_plan_tasks (
    id             BIGSERIAL PRIMARY KEY,
    project_id     BIGINT       NOT NULL REFERENCES projects (id),
    title          VARCHAR(200) NOT NULL,
    deadline       DATE         NOT NULL,
    responsible_id BIGINT       NOT NULL REFERENCES users (id),
    completed_at   TIMESTAMPTZ,
    completed_by   BIGINT REFERENCES users (id),
    created_by     BIGINT       NOT NULL REFERENCES users (id),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_task_completion CHECK ((completed_at IS NULL) = (completed_by IS NULL))
);
CREATE INDEX idx_project_plan_tasks_project ON project_plan_tasks (project_id);
