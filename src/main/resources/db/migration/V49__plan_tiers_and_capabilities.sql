-- =====================================================================================================================
-- V49 · Más planes (Básico, Pro, Liga), límites nuevos y capacidades editables
--
--   1. `billing_plans` pasa de dos planes (FREE y PRO) a cuatro: se suman BASIC y LEAGUE. Su moneda y los días que cubre
--      un pago salen del plan PRO ya existente (lo que el propietario haya editado), solo el precio y los límites son nuevos.
--   2. `billing_plan_limits`: los límites de cada plan. Se suman `MAX_SPORT_COMPLEXES` y `MAX_ADMINISTRATORS`; un límite
--      sin fila sigue siendo ilimitado (Liga no tiene ninguno). PRO, que antes era ilimitado, recibe los suyos.
--   3. `billing_plan_capabilities`: lo que un plan incluye o no (casilla marcada = incluido), a diferencia de un límite
--      que lleva un número. Hoy: formatos avanzados de evento y exportar reportes (ver `PlanCapability`).
--   4. `organization_subscriptions.covered_plan`: qué plan de pago rige mientras la organización está cubierta (la prueba
--      y los pagos); lo que existía era Pro. `payments.plan_tier`: qué plan compró cada pago (todos los anteriores, Pro).
--
-- Los valores de abajo solo siembran: después el propietario edita cada plan desde «Pagos y planes».
-- Es idempotente (IF NOT EXISTS / ON CONFLICT DO NOTHING), como las anteriores.
-- =====================================================================================================================


-- 0. Restricciones CHECK antiguas sobre los planes
-- Una base que aplicó una versión anterior de V46/V47 puede traer un CHECK que solo admite los valores de entonces
-- (p. ej. `billing_plans_tier_check`: FREE y PRO), y rechazaría BASIC y LEAGUE. Se quitan todos los CHECK que miran
-- estas columnas: los valores válidos los gobiernan los enums de Java (`PlanTier`, `PlanFeature`, `PlanCapability`).
DO $$
DECLARE
    old_check RECORD;
BEGIN
    FOR old_check IN
        SELECT c.conrelid::regclass AS table_name, c.conname
        FROM pg_constraint c
        WHERE c.contype = 'c'
          AND c.conrelid IN ('billing_plans'::regclass, 'billing_plan_limits'::regclass,
                             'organization_subscriptions'::regclass, 'payments'::regclass)
          AND pg_get_constraintdef(c.oid) ~* '(tier|feature|covered_plan|plan_tier)'
    LOOP
        EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', old_check.table_name, old_check.conname);
    END LOOP;
END $$;


-- 1. Los planes nuevos
INSERT INTO billing_plans (id, tier, name, description, price_cents, currency, period_days, created_at, updated_at)
SELECT gen_random_uuid(), seed.tier, NULL, NULL, seed.price_cents, pro.currency, pro.period_days,
       LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
FROM (VALUES ('BASIC', 800), ('LEAGUE', 3500)) AS seed (tier, price_cents)
CROSS JOIN (SELECT currency, period_days FROM billing_plans WHERE tier = 'PRO' AND deleted_at IS NULL LIMIT 1) AS pro
WHERE NOT EXISTS (SELECT 1 FROM billing_plans p WHERE p.tier = seed.tier AND p.deleted_at IS NULL);


-- 2. Los límites de cada plan (Liga: ninguno)
INSERT INTO billing_plan_limits (plan_id, feature, limit_value)
SELECT p.id, seed.feature, seed.limit_value
FROM billing_plans p
JOIN (VALUES
        ('FREE',  'MAX_ACTIVE_EVENTS',   1), ('FREE',  'MAX_TEAMS_PER_EVENT',  8),
        ('FREE',  'MAX_SPORT_COMPLEXES', 1), ('FREE',  'MAX_ADMINISTRATORS',   1),
        ('BASIC', 'MAX_ACTIVE_EVENTS',   3), ('BASIC', 'MAX_TEAMS_PER_EVENT', 16),
        ('BASIC', 'MAX_SPORT_COMPLEXES', 2), ('BASIC', 'MAX_ADMINISTRATORS',   2),
        ('PRO',   'MAX_ACTIVE_EVENTS',  10), ('PRO',   'MAX_TEAMS_PER_EVENT', 32),
        ('PRO',   'MAX_SPORT_COMPLEXES', 5), ('PRO',   'MAX_ADMINISTRATORS',   5)
     ) AS seed (tier, feature, limit_value) ON seed.tier = p.tier
WHERE p.deleted_at IS NULL
ON CONFLICT (plan_id, feature) DO NOTHING;


-- 3. Lo que cada plan incluye
CREATE TABLE IF NOT EXISTS billing_plan_capabilities (
    plan_id     UUID NOT NULL REFERENCES billing_plans (id),
    capability  VARCHAR(40) NOT NULL,
    PRIMARY KEY (plan_id, capability)
);

-- Si la tabla ya existía (una base que aplicó una versión anterior de esta migración), puede traer un CHECK con los
-- valores de entonces y rechazaría ADVANCED_FORMATS: se quita por la misma razón que en el paso 0.
DO $$
DECLARE
    old_check RECORD;
BEGIN
    FOR old_check IN
        SELECT c.conname
        FROM pg_constraint c
        WHERE c.contype = 'c' AND c.conrelid = 'billing_plan_capabilities'::regclass
    LOOP
        EXECUTE format('ALTER TABLE billing_plan_capabilities DROP CONSTRAINT %I', old_check.conname);
    END LOOP;
END $$;

INSERT INTO billing_plan_capabilities (plan_id, capability)
SELECT p.id, seed.capability
FROM billing_plans p
JOIN (VALUES
        ('BASIC',  'ADVANCED_FORMATS'), ('BASIC',  'EXPORT_REPORTS'),
        ('PRO',    'ADVANCED_FORMATS'), ('PRO',    'EXPORT_REPORTS'),
        ('LEAGUE', 'ADVANCED_FORMATS'), ('LEAGUE', 'EXPORT_REPORTS')
     ) AS seed (tier, capability) ON seed.tier = p.tier
WHERE p.deleted_at IS NULL
ON CONFLICT (plan_id, capability) DO NOTHING;


-- 4. Qué plan de pago tiene cada organización y qué compró cada pago
ALTER TABLE organization_subscriptions ADD COLUMN IF NOT EXISTS covered_plan VARCHAR(20) NOT NULL DEFAULT 'PRO';

ALTER TABLE payments ADD COLUMN IF NOT EXISTS plan_tier VARCHAR(20);
UPDATE payments SET plan_tier = 'PRO' WHERE plan_tier IS NULL;
