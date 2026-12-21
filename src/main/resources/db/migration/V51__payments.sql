-- Payment management. Customers pay OUTSIDE Grihvasu (no gateway): the system records payment requests, the payments
-- Admin records against them (with proof), and Director verification. A payment request and an individual payment are
-- separate things; payments are never overwritten (corrections are new status + reason + event).

-- Director-owned verification threshold. Both NULL = not configured: then EVERY payment needs Director verification.
-- The boundary (is a payment exactly equal to the threshold verified?) must be chosen together with the amount.
ALTER TABLE commercial_settings
    ADD COLUMN payment_verification_threshold NUMERIC(14, 2) CHECK (payment_verification_threshold >= 0),
    ADD COLUMN payment_threshold_boundary     VARCHAR(12) CHECK (payment_threshold_boundary IN ('ABOVE', 'AT_OR_ABOVE')),
    ADD CONSTRAINT chk_payment_threshold_pair CHECK ((payment_verification_threshold IS NULL) = (payment_threshold_boundary IS NULL));

CREATE TABLE payment_requests (
    id              BIGSERIAL PRIMARY KEY,
    project_id      BIGINT        NOT NULL REFERENCES projects (id),
    -- The accepted quotation this request follows (change orders are not built yet).
    quotation_id    BIGINT        NOT NULL REFERENCES quotations (id),
    category        VARCHAR(24)   NOT NULL CHECK (category IN ('BOOKING_ADVANCE', 'MATERIAL_PROCUREMENT', 'EXECUTION_MILESTONE', 'FINAL')),
    description     VARCHAR(500)  NOT NULL,
    amount          NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    -- false = a payment must equal the whole outstanding amount; true = the quotation terms allow instalments.
    allows_partial  BOOLEAN       NOT NULL DEFAULT FALSE,
    -- The quotation's payment terms (copied) or the Admin's reference to them; never invented by the system.
    terms_reference VARCHAR(1000) NOT NULL,
    due_date        DATE,
    status          VARCHAR(10)   NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'SENT', 'CANCELLED')),
    created_by      BIGINT        NOT NULL REFERENCES users (id),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    sent_by         BIGINT REFERENCES users (id),
    sent_at         TIMESTAMPTZ,
    cancelled_by    BIGINT REFERENCES users (id),
    cancelled_at    TIMESTAMPTZ,
    cancel_reason   VARCHAR(500),
    CONSTRAINT chk_request_sent CHECK ((sent_by IS NULL) = (sent_at IS NULL)),
    CONSTRAINT chk_request_cancel CHECK (
        (status = 'CANCELLED' AND cancelled_by IS NOT NULL AND cancelled_at IS NOT NULL AND cancel_reason IS NOT NULL)
        OR (status <> 'CANCELLED' AND cancelled_by IS NULL AND cancelled_at IS NULL AND cancel_reason IS NULL)),
    CONSTRAINT chk_request_sent_status CHECK (status <> 'SENT' OR sent_at IS NOT NULL)
);
CREATE INDEX idx_payment_requests_project ON payment_requests (project_id, status);

CREATE TABLE payments (
    id                    BIGSERIAL PRIMARY KEY,
    payment_request_id    BIGINT        NOT NULL REFERENCES payment_requests (id),
    project_id            BIGINT        NOT NULL REFERENCES projects (id),
    amount                NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    payment_date          DATE          NOT NULL,
    method                VARCHAR(20)   NOT NULL CHECK (method IN ('CASH', 'BANK_TRANSFER', 'UPI', 'CHEQUE', 'CARD', 'OTHER')),
    reference             VARCHAR(100),
    notes                 VARCHAR(1000),
    status                VARCHAR(24)   NOT NULL CHECK (status IN ('PENDING_VERIFICATION', 'VERIFIED', 'REJECTED', 'WITHDRAWN', 'REVERSED')),
    -- Decided when recorded, from the threshold then in force. false = accepted without a Director (below threshold).
    verification_required BOOLEAN       NOT NULL,
    recorded_by           BIGINT        NOT NULL REFERENCES users (id),
    recorded_at           TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    decided_by            BIGINT REFERENCES users (id),
    decided_at            TIMESTAMPTZ,
    decision_note         VARCHAR(1000),
    CONSTRAINT chk_payment_pending CHECK (status <> 'PENDING_VERIFICATION' OR (decided_by IS NULL AND decided_at IS NULL)),
    -- Four-eyes at the database level: only the recorder may withdraw their own entry; nobody else-decides on their own.
    CONSTRAINT chk_payment_four_eyes CHECK (status = 'WITHDRAWN' OR decided_by IS NULL OR decided_by <> recorded_by),
    CONSTRAINT chk_payment_verified CHECK (status <> 'VERIFIED' OR (verification_required = FALSE AND decided_by IS NULL)
        OR (verification_required = TRUE AND decided_by IS NOT NULL AND decided_at IS NOT NULL)),
    CONSTRAINT chk_payment_reason CHECK (status NOT IN ('REJECTED', 'WITHDRAWN', 'REVERSED')
        OR (decided_by IS NOT NULL AND decided_at IS NOT NULL AND decision_note IS NOT NULL))
);
CREATE INDEX idx_payments_request ON payments (payment_request_id);
CREATE INDEX idx_payments_project ON payments (project_id);
CREATE INDEX idx_payments_status ON payments (status, recorded_at);
-- The same bank/UPI/cheque reference cannot be recorded twice while the earlier entry still counts or is pending.
CREATE UNIQUE INDEX uq_payment_live_reference ON payments (method, lower(reference))
    WHERE reference IS NOT NULL AND status IN ('PENDING_VERIFICATION', 'VERIFIED');

-- Proof files are kept in the database (private by construction: only reachable through an authorised endpoint, never a
-- public URL, and not lost with an ephemeral app disk). Metadata and bytes are separate so lists never load the bytes.
CREATE TABLE payment_proofs (
    id           BIGSERIAL PRIMARY KEY,
    payment_id   BIGINT       NOT NULL REFERENCES payments (id),
    file_name    VARCHAR(200) NOT NULL,
    content_type VARCHAR(50)  NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp', 'application/pdf')),
    size_bytes   INTEGER      NOT NULL CHECK (size_bytes > 0 AND size_bytes <= 5242880),
    sha256       CHAR(64)     NOT NULL,
    uploaded_by  BIGINT       NOT NULL REFERENCES users (id),
    uploaded_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_payment_proof_file UNIQUE (payment_id, sha256)
);
CREATE TABLE payment_proof_content (
    proof_id BIGINT PRIMARY KEY REFERENCES payment_proofs (id),
    content  BYTEA NOT NULL
);

-- Append-only history of everything that happens to requests and payments.
CREATE TABLE payment_events (
    id                 BIGSERIAL PRIMARY KEY,
    payment_request_id BIGINT      NOT NULL REFERENCES payment_requests (id),
    payment_id         BIGINT REFERENCES payments (id),
    event_type         VARCHAR(30) NOT NULL,
    actor_id           BIGINT      NOT NULL REFERENCES users (id),
    note               VARCHAR(1000),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_payment_events_request ON payment_events (payment_request_id, id);
