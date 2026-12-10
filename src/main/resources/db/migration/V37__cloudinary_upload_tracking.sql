-- Uploads into admin-managed catalogue folders (portfolio, categories) are recorded here until they are attached
-- to a category / portfolio item. A sweep queues the ones that stay unattached past the configured expiry for
-- destruction (after re-checking that nothing references them). Rows are deleted on attach.
CREATE TABLE cloudinary_uploads (
    id          BIGSERIAL PRIMARY KEY,
    public_id   VARCHAR(500)  NOT NULL,
    url         VARCHAR(1000) NOT NULL,
    folder      VARCHAR(200)  NOT NULL,
    uploaded_by BIGINT,
    uploaded_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_cloudinary_uploads_public_id UNIQUE (public_id)
);
CREATE INDEX idx_cloudinary_uploads_uploaded_at ON cloudinary_uploads (uploaded_at);
