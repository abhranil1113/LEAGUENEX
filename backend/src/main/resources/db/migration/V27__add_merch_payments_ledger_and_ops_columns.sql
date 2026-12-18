-- LEAGUENEX V27: Merch payment/refund transactions, club financial ledger,
-- training session status, and volunteer shift check-in/out hours tracking.

CREATE TABLE IF NOT EXISTS merch_payment_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    merch_order_id UUID NOT NULL REFERENCES merch_orders(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id),
    transaction_type VARCHAR(20) NOT NULL CHECK (transaction_type IN ('PAYMENT', 'REFUND')),
    provider VARCHAR(40) NOT NULL DEFAULT 'INTERNAL',
    provider_reference VARCHAR(120),
    amount NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(20) NOT NULL CHECK (status IN ('INITIATED', 'CAPTURED', 'FAILED', 'REFUNDED')),
    reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_merch_payment_tx_order ON merch_payment_transactions (merch_order_id, created_at DESC);

CREATE TABLE IF NOT EXISTS financial_ledger_entries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    club_id UUID REFERENCES clubs(id),
    entry_type VARCHAR(10) NOT NULL CHECK (entry_type IN ('CREDIT', 'DEBIT')),
    category VARCHAR(60) NOT NULL,
    reference_type VARCHAR(40) NOT NULL,
    reference_id UUID,
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    description TEXT,
    recorded_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_financial_ledger_org ON financial_ledger_entries (organization_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_financial_ledger_club ON financial_ledger_entries (club_id, created_at DESC);

ALTER TABLE training_sessions
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED'
        CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED'));

ALTER TABLE volunteer_assignments
    ADD COLUMN IF NOT EXISTS checked_in_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS checked_out_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS hours_worked NUMERIC(6,2);
