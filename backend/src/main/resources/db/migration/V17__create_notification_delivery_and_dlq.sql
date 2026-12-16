-- notification_delivery tracks per-channel delivery attempts for a notification.
-- notifications stays as the user-facing record; delivery is operational.
CREATE TABLE notification_delivery (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    notification_id     UUID NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
    channel             VARCHAR(20) NOT NULL
                        CHECK (channel IN ('EMAIL', 'SMS', 'PUSH', 'IN_APP', 'WEBHOOK')),
    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'SENT', 'DELIVERED', 'FAILED', 'BOUNCED')),
    attempt_number      INTEGER NOT NULL DEFAULT 1 CHECK (attempt_number > 0),
    provider            VARCHAR(60),
    provider_message_id VARCHAR(200),
    error_message       TEXT,
    sent_at             TIMESTAMPTZ,
    delivered_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_notification_delivery_lookup ON notification_delivery (notification_id, channel);
CREATE INDEX idx_notification_delivery_pending ON notification_delivery (status, created_at)
    WHERE status IN ('PENDING', 'FAILED');

-- dead_letter_events: consumer-side poison-message record.
CREATE TABLE dead_letter_events (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    original_event_id UUID,
    topic            VARCHAR(255) NOT NULL,
    partition        INTEGER,
    "offset"         BIGINT,
    message_key      VARCHAR(255),
    payload          JSONB NOT NULL,
    headers          JSONB NOT NULL DEFAULT '{}'::jsonb,
    consumer_name    VARCHAR(150),
    failure_reason   TEXT NOT NULL,
    failure_count    INTEGER NOT NULL DEFAULT 1 CHECK (failure_count > 0),
    first_failed_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_failed_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at      TIMESTAMPTZ,
    resolved_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    resolution_note  TEXT
);
CREATE INDEX idx_dead_letter_unresolved ON dead_letter_events (last_failed_at)
    WHERE resolved_at IS NULL;

CREATE TABLE league_announcements (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    league_id    UUID NOT NULL REFERENCES leagues(id) ON DELETE CASCADE,
    season_id    UUID REFERENCES seasons(id) ON DELETE SET NULL,
    title        VARCHAR(200) NOT NULL,
    body         TEXT NOT NULL,
    priority     VARCHAR(20) NOT NULL DEFAULT 'NORMAL'
                 CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    published_at TIMESTAMPTZ,
    expires_at   TIMESTAMPTZ,
    published_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_league_announcements_league ON league_announcements (league_id, published_at DESC)
    WHERE published_at IS NOT NULL;
