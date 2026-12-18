-- LEAGUENEX V34: Production hardening for outbox DEAD_LETTER status & Razorpay webhook idempotency

ALTER TABLE outbox_events
    DROP CONSTRAINT IF EXISTS outbox_events_status_check;

ALTER TABLE outbox_events
    ADD CONSTRAINT outbox_events_status_check
    CHECK (status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED', 'DEAD_LETTER'));

CREATE TABLE IF NOT EXISTS razorpay_webhook_events (
    event_id     VARCHAR(120) PRIMARY KEY,
    event_type   VARCHAR(80) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
