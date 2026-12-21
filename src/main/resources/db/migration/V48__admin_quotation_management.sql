-- Admin-owned quotation management.
--  * quotations gain internal costing (cost, margin, discount), Director-approval state, terms and dispatch data.
--    Customer-facing columns (status, total_amount, line items) keep their meaning, so existing apps keep working.
--  * quotation_cost_lines: INTERNAL costing lines (never returned to customers).
--  * quotation_revisions / quotation_events: immutable snapshot at each dispatch + a full event trail.
--  * commercial_settings: single row; every limit is NULL (= not configured) until the business supplies it.
--  * estimate_inputs: technical estimate inputs from supervisors / technical staff; inputs only, never a quotation.
-- Independent of the V21 gap: new tables, new names (no project_tasks / project_progress_photos).

ALTER TABLE quotations
    ADD COLUMN revision               INTEGER       NOT NULL DEFAULT 1,
    ADD COLUMN margin_percent         NUMERIC(5, 2),
    ADD COLUMN discount_percent       NUMERIC(5, 2) NOT NULL DEFAULT 0,
    ADD COLUMN cost_total             NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN list_price             NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN discount_amount        NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN payment_terms          VARCHAR(1000),
    ADD COLUMN special_terms          VARCHAR(1000),
    ADD COLUMN approval_status        VARCHAR(20)   NOT NULL DEFAULT 'NONE',
    ADD COLUMN approval_reasons       VARCHAR(2000),
    ADD COLUMN approval_requested_by  BIGINT REFERENCES users (id),
    ADD COLUMN approval_requested_at  TIMESTAMPTZ,
    ADD COLUMN approval_decided_by    BIGINT REFERENCES users (id),
    ADD COLUMN approval_decided_at    TIMESTAMPTZ,
    ADD COLUMN approval_comment       VARCHAR(1000),
    ADD COLUMN prepared_by            BIGINT REFERENCES users (id),
    ADD COLUMN last_edited_by         BIGINT REFERENCES users (id),
    ADD COLUMN sent_at                TIMESTAMPTZ,
    ADD COLUMN sent_by                BIGINT REFERENCES users (id);

ALTER TABLE quotations
    ADD CONSTRAINT quotations_approval_status_check
        CHECK (approval_status IN ('NONE', 'NOT_REQUIRED', 'PENDING', 'APPROVED', 'REJECTED'));

-- Quotations that existed before these controls were already offered under the old process: record them as such
-- rather than leaving them looking like unapproved drafts. Their list price is simply what was quoted.
UPDATE quotations SET approval_status = 'NOT_REQUIRED', list_price = total_amount WHERE status <> 'DRAFT';

ALTER TABLE quotation_line_items
    ADD COLUMN kind VARCHAR(10) NOT NULL DEFAULT 'ITEM',
    ADD CONSTRAINT quotation_line_items_kind_check CHECK (kind IN ('ITEM', 'DISCOUNT'));

CREATE TABLE quotation_cost_lines (
    id                      BIGSERIAL PRIMARY KEY,
    quotation_id            BIGINT         NOT NULL REFERENCES quotations (id) ON DELETE CASCADE,
    category                VARCHAR(12)    NOT NULL,
    description             VARCHAR(300)   NOT NULL,
    quantity                NUMERIC(10, 2),
    unit                    VARCHAR(30),
    unit_cost               NUMERIC(12, 2),
    amount                  NUMERIC(12, 2) NOT NULL,
    source_estimate_item_id BIGINT,
    sort_order              INTEGER        NOT NULL DEFAULT 0,
    CONSTRAINT quotation_cost_lines_category_check CHECK (category IN ('MATERIAL', 'LABOUR', 'TRANSPORT', 'OTHER'))
);
CREATE INDEX idx_quotation_cost_lines_quotation ON quotation_cost_lines (quotation_id);

CREATE TABLE quotation_revisions (
    id              BIGSERIAL PRIMARY KEY,
    quotation_id    BIGINT      NOT NULL REFERENCES quotations (id) ON DELETE CASCADE,
    revision_number INTEGER     NOT NULL,
    snapshot        TEXT        NOT NULL,
    created_by      BIGINT      REFERENCES users (id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_quotation_revision UNIQUE (quotation_id, revision_number)
);

CREATE TABLE quotation_events (
    id              BIGSERIAL PRIMARY KEY,
    quotation_id    BIGINT       NOT NULL REFERENCES quotations (id) ON DELETE CASCADE,
    revision_number INTEGER      NOT NULL,
    event_type      VARCHAR(30)  NOT NULL,
    actor_id        BIGINT       REFERENCES users (id),
    note            VARCHAR(1000),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_quotation_events_quotation ON quotation_events (quotation_id, created_at);

CREATE TABLE commercial_settings (
    id                     SMALLINT PRIMARY KEY CHECK (id = 1),
    max_discount_percent   NUMERIC(5, 2),
    min_margin_percent     NUMERIC(5, 2),
    self_approval_allowed  BOOLEAN,
    standard_payment_terms VARCHAR(1000),
    company_name           VARCHAR(200),
    company_address        VARCHAR(500),
    company_phone          VARCHAR(40),
    company_email          VARCHAR(200),
    company_tax_id         VARCHAR(60),
    terms_and_conditions   TEXT,
    tax_statement          VARCHAR(500),
    updated_by             BIGINT REFERENCES users (id),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- One row, every business value NULL: no limit is assumed. Unset limits make the approval check fail closed.
INSERT INTO commercial_settings (id) VALUES (1);

CREATE TABLE estimate_inputs (
    id              BIGSERIAL PRIMARY KEY,
    booking_id      BIGINT      NOT NULL REFERENCES bookings (id),
    site_visit_id   BIGINT      REFERENCES site_visits (id),
    submitted_by    BIGINT      NOT NULL REFERENCES users (id),
    technical_notes TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_estimate_inputs_booking ON estimate_inputs (booking_id);

CREATE TABLE estimate_input_items (
    id                BIGSERIAL PRIMARY KEY,
    estimate_input_id BIGINT         NOT NULL REFERENCES estimate_inputs (id) ON DELETE CASCADE,
    kind              VARCHAR(12)    NOT NULL,
    description       VARCHAR(300)   NOT NULL,
    quantity          NUMERIC(10, 2),
    unit              VARCHAR(30),
    unit_cost         NUMERIC(12, 2),
    amount            NUMERIC(12, 2) NOT NULL,
    sort_order        INTEGER        NOT NULL DEFAULT 0,
    CONSTRAINT estimate_input_items_kind_check CHECK (kind IN ('MATERIAL', 'LABOUR', 'TRANSPORT', 'OTHER'))
);
CREATE INDEX idx_estimate_input_items_input ON estimate_input_items (estimate_input_id);

CREATE TABLE estimate_input_media (
    id                BIGSERIAL PRIMARY KEY,
    estimate_input_id BIGINT        NOT NULL REFERENCES estimate_inputs (id) ON DELETE CASCADE,
    url               VARCHAR(1000) NOT NULL,
    caption           VARCHAR(300),
    uploaded_by       BIGINT        NOT NULL REFERENCES users (id),
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_estimate_input_media_input ON estimate_input_media (estimate_input_id);
