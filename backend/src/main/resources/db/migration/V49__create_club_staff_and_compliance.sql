-- LEAGUENEX V49: Advanced Club Management (Staff Directory & Compliance Documents)

CREATE TABLE IF NOT EXISTS club_staff_directory (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id         UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    full_name       VARCHAR(160) NOT NULL,
    department      VARCHAR(40) NOT NULL DEFAULT 'ADMINISTRATION',
    designation     VARCHAR(100) NOT NULL,
    contact_phone   VARCHAR(30),
    contact_email   VARCHAR(160),
    employment_type VARCHAR(30) NOT NULL DEFAULT 'FULL_TIME',
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_club_staff_club ON club_staff_directory (club_id, department, status);

CREATE TABLE IF NOT EXISTS club_compliance_documents (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    club_id             UUID NOT NULL REFERENCES clubs(id) ON DELETE CASCADE,
    category            VARCHAR(60) NOT NULL,
    document_title      VARCHAR(160) NOT NULL,
    file_upload_id      UUID,
    expiry_date         DATE,
    verification_status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
                        CHECK (verification_status IN ('PENDING', 'UNDER_REVIEW', 'VERIFIED', 'REJECTED', 'EXPIRED', 'REQUIRES_RENEWAL')),
    reviewer_remarks    TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_club_compliance_club_status ON club_compliance_documents (club_id, verification_status);
