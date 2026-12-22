-- LEAGUENEX V42: Advanced BI & Custom Report Builder

CREATE TABLE IF NOT EXISTS custom_reports (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                    VARCHAR(160) NOT NULL,
    description             TEXT,
    dataset_id              VARCHAR(80) NOT NULL,
    dimensions_json         JSONB NOT NULL DEFAULT '[]'::jsonb,
    metrics_json            JSONB NOT NULL DEFAULT '[]'::jsonb,
    filters_json            JSONB NOT NULL DEFAULT '[]'::jsonb,
    sorting_json            JSONB NOT NULL DEFAULT '[]'::jsonb,
    calculated_fields_json  JSONB NOT NULL DEFAULT '[]'::jsonb,
    chart_type              VARCHAR(40) NOT NULL DEFAULT 'TABLE'
                            CHECK (chart_type IN ('TABLE', 'BAR', 'LINE', 'PIE', 'AREA', 'KPI')),
    visibility              VARCHAR(30) NOT NULL DEFAULT 'PRIVATE'
                            CHECK (visibility IN ('PRIVATE', 'ORGANIZATION', 'LEAGUE', 'PUBLIC')),
    organization_id         UUID REFERENCES organizations(id) ON DELETE CASCADE,
    league_id               UUID REFERENCES leagues(id) ON DELETE CASCADE,
    created_by              UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_custom_reports_owner ON custom_reports (created_by, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_custom_reports_org_league ON custom_reports (organization_id, league_id);

CREATE TABLE IF NOT EXISTS report_schedules (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id       UUID NOT NULL REFERENCES custom_reports(id) ON DELETE CASCADE,
    frequency       VARCHAR(20) NOT NULL CHECK (frequency IN ('DAILY', 'WEEKLY', 'MONTHLY', 'CRON')),
    cron_expression VARCHAR(80),
    timezone        VARCHAR(60) NOT NULL DEFAULT 'UTC',
    recipients_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    export_format   VARCHAR(10) NOT NULL DEFAULT 'CSV' CHECK (export_format IN ('CSV', 'XLSX', 'PDF')),
    enabled         BOOLEAN NOT NULL DEFAULT TRUE,
    last_run_at     TIMESTAMPTZ,
    created_by      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_report_schedules_report ON report_schedules (report_id, enabled);

CREATE TABLE IF NOT EXISTS report_executions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id       UUID NOT NULL REFERENCES custom_reports(id) ON DELETE CASCADE,
    schedule_id     UUID REFERENCES report_schedules(id) ON DELETE SET NULL,
    trigger_type    VARCHAR(20) NOT NULL CHECK (trigger_type IN ('MANUAL', 'SCHEDULED')),
    requested_by    UUID REFERENCES users(id) ON DELETE SET NULL,
    status          VARCHAR(20) NOT NULL CHECK (status IN ('RUNNING', 'COMPLETED', 'FAILED')),
    row_count       INTEGER NOT NULL DEFAULT 0,
    export_format   VARCHAR(10) NOT NULL DEFAULT 'JSON',
    error_message   TEXT,
    started_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at    TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_report_executions_report ON report_executions (report_id, started_at DESC);
