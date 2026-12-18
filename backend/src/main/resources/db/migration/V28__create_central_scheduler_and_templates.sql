-- LEAGUENEX V28: Centralized Scheduler Engine, Configurable Reminder Rules,
-- Notification Templates, Delivery Lease/Retry Tracking, and Quiet Hours.

ALTER TABLE user_preferences
    ADD COLUMN IF NOT EXISTS notification_push BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS notification_sms  BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS quiet_hours_start TIME,
    ADD COLUMN IF NOT EXISTS quiet_hours_end   TIME;

ALTER TABLE notification_delivery
    ADD COLUMN IF NOT EXISTS attempt_count  INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS max_attempts   INTEGER NOT NULL DEFAULT 5,
    ADD COLUMN IF NOT EXISTS next_retry_at  TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS claimed_at     TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS lease_until    TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS correlation_id VARCHAR(100),
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(150);

CREATE INDEX IF NOT EXISTS idx_notification_delivery_due
    ON notification_delivery (status, next_retry_at, lease_until)
    WHERE status IN ('PENDING', 'FAILED');

CREATE TABLE IF NOT EXISTS notification_delivery_attempts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    delivery_id     UUID NOT NULL REFERENCES notification_delivery(id) ON DELETE CASCADE,
    attempt_number  INTEGER NOT NULL,
    channel         VARCHAR(20) NOT NULL,
    provider        VARCHAR(60),
    status          VARCHAR(20) NOT NULL CHECK (status IN ('SENT', 'FAILED', 'SKIPPED')),
    error_message   TEXT,
    correlation_id  VARCHAR(100),
    attempted_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_notification_delivery_attempts_delivery
    ON notification_delivery_attempts (delivery_id, attempted_at DESC);

CREATE TABLE IF NOT EXISTS reminder_rules (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID REFERENCES organizations(id) ON DELETE CASCADE,
    event_type      VARCHAR(60) NOT NULL,
    offset_minutes  INTEGER NOT NULL CHECK (offset_minutes >= 0),
    reminder_label  VARCHAR(60) NOT NULL,
    enabled         BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, event_type, offset_minutes)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_reminder_rules_global
    ON reminder_rules (event_type, offset_minutes)
    WHERE organization_id IS NULL;

CREATE TABLE IF NOT EXISTS notification_templates (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_type         VARCHAR(60) NOT NULL UNIQUE,
    title_template     VARCHAR(200) NOT NULL,
    body_template      TEXT NOT NULL,
    deep_link_template VARCHAR(255) NOT NULL,
    active             BOOLEAN NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS scheduled_jobs (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_type                VARCHAR(60) NOT NULL DEFAULT 'EVENT_REMINDER',
    aggregate_type          VARCHAR(60) NOT NULL,
    aggregate_id            UUID NOT NULL,
    organization_id         UUID REFERENCES organizations(id) ON DELETE SET NULL,
    recipient_user_id       UUID REFERENCES users(id) ON DELETE CASCADE,
    scheduled_at            TIMESTAMPTZ NOT NULL,
    event_start_at          TIMESTAMPTZ NOT NULL,
    schedule_version        INTEGER NOT NULL DEFAULT 1 CHECK (schedule_version > 0),
    reminder_offset_minutes INTEGER NOT NULL DEFAULT 0 CHECK (reminder_offset_minutes >= 0),
    reminder_label          VARCHAR(60) NOT NULL,
    payload                 JSONB NOT NULL DEFAULT '{}'::jsonb,
    status                  VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                            CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'CANCELLED', 'FAILED')),
    attempt_count           INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    max_attempts            INTEGER NOT NULL DEFAULT 5 CHECK (max_attempts > 0),
    next_retry_at           TIMESTAMPTZ,
    claimed_at              TIMESTAMPTZ,
    lease_until             TIMESTAMPTZ,
    idempotency_key         VARCHAR(200) NOT NULL UNIQUE,
    last_error              TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at            TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_scheduled_jobs_due
    ON scheduled_jobs (status, scheduled_at, next_retry_at, lease_until)
    WHERE status IN ('PENDING', 'PROCESSING');
CREATE INDEX IF NOT EXISTS idx_scheduled_jobs_aggregate
    ON scheduled_jobs (aggregate_type, aggregate_id, status);
CREATE INDEX IF NOT EXISTS idx_scheduled_jobs_recipient
    ON scheduled_jobs (recipient_user_id, scheduled_at)
    WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS idx_scheduled_jobs_org
    ON scheduled_jobs (organization_id, status, scheduled_at);

CREATE TABLE IF NOT EXISTS scheduled_job_executions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_id          UUID NOT NULL REFERENCES scheduled_jobs(id) ON DELETE CASCADE,
    attempt_number  INTEGER NOT NULL,
    status          VARCHAR(20) NOT NULL CHECK (status IN ('COMPLETED', 'RETRY_SCHEDULED', 'FAILED', 'CANCELLED')),
    error_message   TEXT,
    correlation_id  VARCHAR(100),
    started_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_scheduled_job_executions_job
    ON scheduled_job_executions (job_id, started_at DESC);

-- Seed default global reminder rules (offsets in minutes)
INSERT INTO reminder_rules (organization_id, event_type, offset_minutes, reminder_label) VALUES
    (NULL, 'MATCH_FIXTURE', 1440, '24 hours'),
    (NULL, 'MATCH_FIXTURE', 60, '1 hour'),
    (NULL, 'MATCH_FIXTURE', 10, '10 minutes'),
    (NULL, 'TRAINING_SESSION', 1440, '24 hours'),
    (NULL, 'TRAINING_SESSION', 60, '1 hour'),
    (NULL, 'TRAINING_SESSION', 10, '10 minutes'),
    (NULL, 'ACADEMY_SESSION', 1440, '24 hours'),
    (NULL, 'ACADEMY_SESSION', 60, '1 hour'),
    (NULL, 'ACADEMY_SESSION', 10, '10 minutes'),
    (NULL, 'REFEREE_ASSIGNMENT', 1440, '24 hours'),
    (NULL, 'REFEREE_ASSIGNMENT', 60, '1 hour'),
    (NULL, 'REFEREE_ASSIGNMENT', 10, '10 minutes'),
    (NULL, 'VOLUNTEER_SHIFT', 1440, '24 hours'),
    (NULL, 'VOLUNTEER_SHIFT', 60, '1 hour'),
    (NULL, 'VOLUNTEER_SHIFT', 10, '10 minutes'),
    (NULL, 'TRAVEL_DEPARTURE', 1440, '24 hours'),
    (NULL, 'TRAVEL_DEPARTURE', 60, '1 hour'),
    (NULL, 'FANTASY_DEADLINE', 1440, '24 hours'),
    (NULL, 'FANTASY_DEADLINE', 60, '1 hour'),
    (NULL, 'FANTASY_DEADLINE', 10, '10 minutes'),
    (NULL, 'REGISTRATION_DEADLINE', 10080, '7 days'),
    (NULL, 'REGISTRATION_DEADLINE', 1440, '1 day'),
    (NULL, 'REGISTRATION_DEADLINE', 60, '1 hour'),
    (NULL, 'TRANSFER_WINDOW_DEADLINE', 10080, '7 days'),
    (NULL, 'TRANSFER_WINDOW_DEADLINE', 1440, '1 day'),
    (NULL, 'TRANSFER_WINDOW_DEADLINE', 60, '1 hour'),
    (NULL, 'CONTRACT_EXPIRY', 43200, '30 days'),
    (NULL, 'CONTRACT_EXPIRY', 10080, '7 days'),
    (NULL, 'CONTRACT_EXPIRY', 1440, '1 day'),
    (NULL, 'EQUIPMENT_MAINTENANCE', 10080, '7 days'),
    (NULL, 'EQUIPMENT_MAINTENANCE', 1440, '1 day'),
    (NULL, 'MEDIA_STREAM_PUBLISH', 60, '1 hour'),
    (NULL, 'MEDIA_STREAM_PUBLISH', 10, '10 minutes')
ON CONFLICT DO NOTHING;

-- Seed reusable notification templates
INSERT INTO notification_templates (event_type, title_template, body_template, deep_link_template) VALUES
    ('MATCH_FIXTURE', 'Upcoming Match Reminder', 'Your match {eventTitle} is scheduled for {eventDate} at {eventTime}. Venue: {venue}. Begins in {reminderOffset}.', '/matches'),
    ('TRAINING_SESSION', 'Upcoming Training Session', 'Training session {eventTitle} is scheduled for {eventDate} at {eventTime}. Location: {venue}. Begins in {reminderOffset}.', '/hub'),
    ('ACADEMY_SESSION', 'Academy Session Reminder', 'Academy session {eventTitle} is scheduled for {eventDate} at {eventTime}. Location: {venue}. Begins in {reminderOffset}.', '/hub'),
    ('REFEREE_ASSIGNMENT', 'Match Officiating Assignment Reminder', 'You are assigned to officiate {eventTitle} on {eventDate} at {eventTime}. Venue: {venue}. Begins in {reminderOffset}.', '/matches'),
    ('VOLUNTEER_SHIFT', 'Volunteer Shift Reminder', 'Your volunteer shift {eventTitle} starts on {eventDate} at {eventTime}. Venue: {venue}. Begins in {reminderOffset}.', '/hub'),
    ('TRAVEL_DEPARTURE', 'Team Travel Departure Reminder', 'Travel plan {eventTitle} departs on {eventDate} at {eventTime}. Destination: {venue}. Departs in {reminderOffset}.', '/hub'),
    ('FANTASY_DEADLINE', 'Fantasy Lineup Deadline', 'Fantasy lineup deadline for {eventTitle} closes on {eventDate} at {eventTime} (in {reminderOffset}).', '/hub'),
    ('REGISTRATION_DEADLINE', 'Registration Deadline Reminder', 'Registration period {eventTitle} closes on {eventDate} at {eventTime} (in {reminderOffset}).', '/registrations'),
    ('TRANSFER_WINDOW_DEADLINE', 'Transfer Window Deadline Reminder', 'Transfer window {eventTitle} closes on {eventDate} at {eventTime} (in {reminderOffset}).', '/transfers'),
    ('CONTRACT_EXPIRY', 'Player Contract Expiry Notice', 'Contract {eventTitle} expires on {eventDate} ({reminderOffset} remaining).', '/contracts'),
    ('EQUIPMENT_MAINTENANCE', 'Equipment Maintenance Due', 'Scheduled maintenance for {eventTitle} is due on {eventDate} ({reminderOffset} remaining).', '/hub'),
    ('MEDIA_STREAM_PUBLISH', 'Scheduled Broadcast / Publication Reminder', '{eventTitle} is scheduled for {eventDate} at {eventTime} (in {reminderOffset}).', '/hub')
ON CONFLICT (event_type) DO NOTHING;
