-- LEAGUENEX V36: Presigned & Multipart Upload Sessions for Scalable Object Storage

CREATE TABLE IF NOT EXISTS file_upload_sessions (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    file_id            UUID REFERENCES file_uploads(id) ON DELETE SET NULL,
    object_key         VARCHAR(255) NOT NULL UNIQUE,
    provider           VARCHAR(30) NOT NULL DEFAULT 'LOCAL',
    bucket             VARCHAR(120) NOT NULL DEFAULT 'leaguenex-private',
    original_filename  VARCHAR(255) NOT NULL,
    mime_type          VARCHAR(120) NOT NULL,
    expected_size      BIGINT NOT NULL CHECK (expected_size > 0),
    actual_size        BIGINT,
    checksum_sha256    VARCHAR(64),
    upload_method      VARCHAR(20) NOT NULL CHECK (upload_method IN ('SINGLE_PUT', 'MULTIPART')),
    multipart_upload_id VARCHAR(200),
    status             VARCHAR(20) NOT NULL DEFAULT 'INITIATED'
                       CHECK (status IN ('INITIATED', 'UPLOADING', 'UPLOADED', 'SCANNING', 'READY', 'REJECTED', 'FAILED', 'ABORTED', 'EXPIRED')),
    owner_type         VARCHAR(40) NOT NULL,
    owner_id           UUID NOT NULL,
    uploaded_by        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    scan_status        VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (scan_status IN ('PENDING', 'CLEAN', 'INFECTED', 'FAILED')),
    scan_completed_at  TIMESTAMPTZ,
    failure_reason     TEXT,
    provider_etag      VARCHAR(120),
    expires_at         TIMESTAMPTZ NOT NULL,
    completed_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_upload_sessions_owner ON file_upload_sessions (owner_type, owner_id);
CREATE INDEX IF NOT EXISTS idx_upload_sessions_status_exp ON file_upload_sessions (status, expires_at);
