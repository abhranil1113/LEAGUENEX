-- LEAGUENEX V38: Centralized Support Ticket Management & Application Performance Monitoring

CREATE TABLE IF NOT EXISTS support_tickets (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_code    VARCHAR(30) NOT NULL UNIQUE,
    user_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    user_role      VARCHAR(40) NOT NULL,
    portal_name    VARCHAR(60) NOT NULL,
    module_name    VARCHAR(80),
    category       VARCHAR(60) NOT NULL,
    priority       VARCHAR(20) NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'CRITICAL')),
    status         VARCHAR(30) NOT NULL DEFAULT 'OPEN'
                   CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'IN_PROGRESS', 'WAITING_FOR_USER', 'RESOLVED', 'CLOSED')),
    subject        VARCHAR(200) NOT NULL,
    description    TEXT NOT NULL,
    page_url       VARCHAR(300),
    browser_info   VARCHAR(200),
    app_version    VARCHAR(40),
    attachment_key VARCHAR(255),
    assigned_to    UUID REFERENCES users(id) ON DELETE SET NULL,
    resolved_at    TIMESTAMPTZ,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_support_tickets_user ON support_tickets (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_tickets_status ON support_tickets (status, priority, portal_name);

CREATE TABLE IF NOT EXISTS support_ticket_messages (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id        UUID NOT NULL REFERENCES support_tickets(id) ON DELETE CASCADE,
    sender_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    sender_role      VARCHAR(40) NOT NULL,
    is_internal_note BOOLEAN NOT NULL DEFAULT FALSE,
    message          TEXT NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS support_ticket_history (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id   UUID NOT NULL REFERENCES support_tickets(id) ON DELETE CASCADE,
    actor_id    UUID REFERENCES users(id) ON DELETE SET NULL,
    from_status VARCHAR(30),
    to_status   VARCHAR(30) NOT NULL,
    note        TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS application_error_logs (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    portal_name      VARCHAR(60) NOT NULL,
    module_name      VARCHAR(80),
    http_method      VARCHAR(10),
    endpoint         VARCHAR(255),
    status_code      INTEGER,
    response_time_ms BIGINT,
    error_message    TEXT,
    correlation_id   VARCHAR(80),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_app_error_logs_created ON application_error_logs (created_at DESC, portal_name);
