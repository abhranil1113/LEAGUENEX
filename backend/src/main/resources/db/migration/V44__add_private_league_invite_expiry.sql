-- LEAGUENEX V44: Private fantasy league invite expiration and revocation

ALTER TABLE private_fantasy_leagues
    ADD COLUMN IF NOT EXISTS invite_expires_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS invite_revoked BOOLEAN NOT NULL DEFAULT FALSE;
