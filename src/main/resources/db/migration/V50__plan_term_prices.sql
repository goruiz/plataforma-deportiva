-- =====================================================================================================================
-- V50 · Precios por período (trimestral, semestral y anual) de cada plan de pago
--
-- Cada plan de pago tenía un solo precio (el del período habitual, `billing_plans.price_cents`). Ahora puede tener, además,
-- el precio de una oferta más larga: trimestral (3 meses), semestral (6) y anual (12). Un plazo sin fila no tiene precio
-- especial: cuesta el precio habitual por sus meses. El propietario los edita desde «Pagos y planes» → «Editar plan».
--
-- Los valores de abajo solo siembran (con un descuento sobre el precio habitual); después son suyos. Es idempotente.
-- =====================================================================================================================

CREATE TABLE IF NOT EXISTS billing_plan_term_prices (
    plan_id     UUID        NOT NULL REFERENCES billing_plans (id),
    term        VARCHAR(20) NOT NULL,
    price_cents INTEGER     NOT NULL,
    PRIMARY KEY (plan_id, term)
);

-- Si la tabla ya existía (una base que aplicó una versión anterior), puede traer un CHECK con los plazos de entonces:
-- los valores válidos los gobierna el enum `BillingTerm` de Java.
DO $$
DECLARE
    old_check RECORD;
BEGIN
    FOR old_check IN
        SELECT c.conname
        FROM pg_constraint c
        WHERE c.contype = 'c' AND c.conrelid = 'billing_plan_term_prices'::regclass
    LOOP
        EXECUTE format('ALTER TABLE billing_plan_term_prices DROP CONSTRAINT %I', old_check.conname);
    END LOOP;
END $$;

INSERT INTO billing_plan_term_prices (plan_id, term, price_cents)
SELECT p.id, seed.term, seed.price_cents
FROM billing_plans p
JOIN (VALUES
        ('BASIC',  'QUARTERLY',   2200), ('BASIC',  'SEMIANNUAL',   4200), ('BASIC',  'ANNUAL',   8000),
        ('PRO',    'QUARTERLY',   4100), ('PRO',    'SEMIANNUAL',   7800), ('PRO',    'ANNUAL',  15000),
        ('LEAGUE', 'QUARTERLY',   9500), ('LEAGUE', 'SEMIANNUAL',  18000), ('LEAGUE', 'ANNUAL',  35000)
     ) AS seed (tier, term, price_cents) ON seed.tier = p.tier
WHERE p.deleted_at IS NULL
ON CONFLICT (plan_id, term) DO NOTHING;
