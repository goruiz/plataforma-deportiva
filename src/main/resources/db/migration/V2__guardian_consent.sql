-- When a minor who needs it declared having a parent's or legal guardian's authorization to hold an account
-- (app.accounts.guardian-consent-age); null for everyone else.
ALTER TABLE users ADD COLUMN IF NOT EXISTS guardian_consent_at timestamp(6) without time zone;
