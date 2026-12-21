-- Site visits: an internal visit to a customer's premises, scheduled by Admin and carried out by a supervisor or
-- technical person. Everything recorded on a visit (requirements, measurements, photos, report, handoff) is internal;
-- the customer only ever sees date/time, visitor name and status. Independent of the V21 gap: new tables, new names.
CREATE TABLE site_visits (
    id                    BIGSERIAL PRIMARY KEY,
    booking_id            BIGINT       NOT NULL REFERENCES bookings (id),
    visitor_id            BIGINT       NOT NULL REFERENCES users (id),
    scheduled_at          TIMESTAMPTZ  NOT NULL,
    status                VARCHAR(20)  NOT NULL,
    customer_requirements TEXT,
    inspection_report     TEXT,
    technical_handoff     TEXT,
    cancellation_reason   VARCHAR(300),
    completed_at          TIMESTAMPTZ,
    created_by            BIGINT       NOT NULL REFERENCES users (id),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT site_visits_status_check CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED'))
);

CREATE INDEX idx_site_visits_booking ON site_visits (booking_id);
CREATE INDEX idx_site_visits_visitor_status ON site_visits (visitor_id, status, scheduled_at);
CREATE INDEX idx_site_visits_status_scheduled ON site_visits (status, scheduled_at);
-- At most one live visit per request: change the time with "reschedule" instead of booking a second one.
CREATE UNIQUE INDEX uq_site_visits_one_scheduled_per_booking ON site_visits (booking_id) WHERE status = 'SCHEDULED';

CREATE TABLE site_visit_measurements (
    id            BIGSERIAL PRIMARY KEY,
    site_visit_id BIGINT        NOT NULL REFERENCES site_visits (id) ON DELETE CASCADE,
    area_label    VARCHAR(120)  NOT NULL,
    length_value  NUMERIC(10, 2),
    width_value   NUMERIC(10, 2),
    height_value  NUMERIC(10, 2),
    unit          VARCHAR(10)   NOT NULL,
    notes         VARCHAR(500),
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT site_visit_measurements_unit_check CHECK (unit IN ('FT', 'IN', 'M', 'CM', 'MM'))
);

CREATE INDEX idx_site_visit_measurements_visit ON site_visit_measurements (site_visit_id);

CREATE TABLE site_visit_media (
    id            BIGSERIAL PRIMARY KEY,
    site_visit_id BIGINT        NOT NULL REFERENCES site_visits (id) ON DELETE CASCADE,
    media_type    VARCHAR(10)   NOT NULL,
    url           VARCHAR(1000) NOT NULL,
    caption       VARCHAR(300),
    uploaded_by   BIGINT        NOT NULL REFERENCES users (id),
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT site_visit_media_type_check CHECK (media_type IN ('PHOTO', 'VIDEO'))
);

CREATE INDEX idx_site_visit_media_visit ON site_visit_media (site_visit_id);
