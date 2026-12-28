-- No paid plan is unlimited in teams any more: each one covers a total of active teams, with two larger plans and a
-- quoted one above the League plan. The owner can still edit every value from «Pagos y planes».

-- The teams agreed with an organization on the quoted plan (null on any other plan).
-- IF NOT EXISTS: a database the tests ran against may already have it (they let Hibernate update the schema).
ALTER TABLE organization_subscriptions ADD COLUMN IF NOT EXISTS custom_team_limit integer;

INSERT INTO billing_plans (id, created_at, updated_at, currency, period_days, price_cents, tier) VALUES
    (gen_random_uuid(), now(), now(), 'USD', 30, 9000, 'NATIONAL'),
    (gen_random_uuid(), now(), now(), 'USD', 30, 18000, 'NATIONAL_PLUS'),
    (gen_random_uuid(), now(), now(), 'USD', 30, 0, 'CUSTOM');

-- CUSTOM has no row here: its limit is the one agreed with each organization.
INSERT INTO billing_plan_limits (plan_id, limit_value, feature)
SELECT plan.id, limits.teams, 'MAX_TEAMS'
FROM billing_plans plan
JOIN (VALUES ('FREE', 8), ('BASIC', 16), ('PRO', 32), ('LEAGUE', 64), ('NATIONAL', 200), ('NATIONAL_PLUS', 500))
    AS limits (tier, teams) ON limits.tier = plan.tier
WHERE plan.deleted_at IS NULL;

INSERT INTO billing_plan_capabilities (plan_id, capability)
SELECT plan.id, capabilities.capability
FROM billing_plans plan
CROSS JOIN (VALUES ('ADVANCED_FORMATS'), ('EXPORT_REPORTS')) AS capabilities (capability)
WHERE plan.tier IN ('NATIONAL', 'NATIONAL_PLUS', 'CUSTOM') AND plan.deleted_at IS NULL;

INSERT INTO billing_plan_term_prices (plan_id, term, price_cents)
SELECT plan.id, prices.term, prices.price_cents
FROM billing_plans plan
JOIN (VALUES ('NATIONAL', 'QUARTERLY', 24500), ('NATIONAL', 'SEMIANNUAL', 46000), ('NATIONAL', 'ANNUAL', 90000),
             ('NATIONAL_PLUS', 'QUARTERLY', 49000), ('NATIONAL_PLUS', 'SEMIANNUAL', 92000), ('NATIONAL_PLUS', 'ANNUAL', 180000))
    AS prices (tier, term, price_cents) ON prices.tier = plan.tier
WHERE plan.deleted_at IS NULL;
