CREATE TABLE file_uploads (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_type         VARCHAR(60) NOT NULL,
    owner_id           UUID,
    storage_key        VARCHAR(500) NOT NULL UNIQUE,
    original_filename  VARCHAR(255),
    mime_type          VARCHAR(120),
    size_bytes         BIGINT CHECK (size_bytes IS NULL OR size_bytes >= 0),
    checksum_sha256    CHAR(64),
    virus_scan_status  VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                       CHECK (virus_scan_status IN ('PENDING', 'CLEAN', 'INFECTED', 'SKIPPED')),
    virus_scanned_at   TIMESTAMPTZ,
    uploaded_by        UUID REFERENCES users(id) ON DELETE SET NULL,
    uploaded_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_file_uploads_owner ON file_uploads (owner_type, owner_id);
CREATE INDEX idx_file_uploads_pending_scan ON file_uploads (uploaded_at)
    WHERE virus_scan_status = 'PENDING';

CREATE TABLE system_settings (
    key         VARCHAR(120) PRIMARY KEY,
    value       JSONB NOT NULL,
    description TEXT,
    updated_by  UUID REFERENCES users(id) ON DELETE SET NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
