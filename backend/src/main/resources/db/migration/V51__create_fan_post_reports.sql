CREATE TABLE IF NOT EXISTS fan_post_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    post_id UUID NOT NULL,
    reporter_user_id UUID NOT NULL,
    reason VARCHAR(40) NOT NULL CHECK (reason IN ('SPAM', 'HARASSMENT', 'HATE_SPEECH', 'MISINFORMATION', 'INAPPROPRIATE', 'OTHER')),
    description TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'UNDER_REVIEW', 'RESOLVED', 'DISMISSED')),
    moderator_user_id UUID,
    moderation_note TEXT,
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_fan_post_report_unique_user UNIQUE (post_id, reporter_user_id)
);

CREATE INDEX IF NOT EXISTS idx_fan_post_reports_status_created
    ON fan_post_reports (status, created_at DESC);
