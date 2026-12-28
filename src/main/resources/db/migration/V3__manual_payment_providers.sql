-- Payments registered by hand are stored as MANUAL_*; the initial check only allowed the removed gateway providers,
-- so every manual payment was rejected by the database.
ALTER TABLE payments DROP CONSTRAINT payments_provider_check;

ALTER TABLE payments ADD CONSTRAINT payments_provider_check
    CHECK (provider IN ('MANUAL_TRANSFER', 'MANUAL_CASH', 'MANUAL_COURTESY', 'SIMULATED', 'PAYPHONE'));
