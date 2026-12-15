-- =====================================================================================================================
-- V47 · Planes editables por el propietario y «Mi plan» solo para las organizaciones
--
--   1. `billing_plans`: un registro por plan (FREE y PRO) con lo que el propietario puede editar desde «Pagos y planes»:
--      el nombre y la descripción que se muestran, y el precio, la moneda y los días que cubre un pago (estos tres solo
--      cuentan en el plan de pago). Los precios y límites que antes vivían en `application.properties` pasan aquí; esos
--      valores del archivo solo siembran esta migración, después manda la base.
--   2. `billing_plan_limits`: qué límites tiene cada plan. Cada fila es un elemento de la lista de límites que el
--      propietario elige (`feature`, ver `PlanFeature`) con su valor; un límite que no tiene fila no existe, es decir, es
--      ilimitado. Así agregar un límite nuevo es un valor más del enum, sin cambiar la tabla.
--   3. `menu.organization_only`: opciones que son de la organización y no del propietario («Mi plan»). El propietario
--      ve todas las opciones activas, así que sin esta marca veía «Mi plan», que no le sirve: no tiene organización ni paga.
--      `GET /menu/for-current-user` no se la entrega, como pasa con `mobile_only` en la app móvil.
--
-- Es idempotente (IF NOT EXISTS / NOT EXISTS), como las anteriores.
--
-- Placeholders de Flyway (se definen en application.properties; solo siembran, después editan los planes desde el panel):
--   ${billing_price_cents}, ${billing_currency}, ${billing_period_days},
--   ${billing_free_max_active_events}, ${billing_free_max_teams_per_event}.
-- =====================================================================================================================


-- 1. Los planes
CREATE TABLE IF NOT EXISTS billing_plans (
    id           UUID PRIMARY KEY,
    tier         VARCHAR(20) NOT NULL,
    name         VARCHAR(100),
    description  VARCHAR(500),
    price_cents  INTEGER NOT NULL DEFAULT 0,
    currency     VARCHAR(3) NOT NULL,
    period_days  INTEGER NOT NULL,
    created_by   UUID,
    created_at   TIMESTAMP(6) NOT NULL,
    updated_by   UUID,
    updated_at   TIMESTAMP(6),
    deleted_by   UUID,
    deleted_at   TIMESTAMP(6)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_billing_plans_tier ON billing_plans (tier) WHERE deleted_at IS NULL;

INSERT INTO billing_plans (id, tier, name, description, price_cents, currency, period_days, created_at, updated_at)
SELECT gen_random_uuid(), 'FREE', NULL, NULL, 0, '${billing_currency}', ${billing_period_days},
       LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
WHERE NOT EXISTS (SELECT 1 FROM billing_plans WHERE tier = 'FREE' AND deleted_at IS NULL);

INSERT INTO billing_plans (id, tier, name, description, price_cents, currency, period_days, created_at, updated_at)
SELECT gen_random_uuid(), 'PRO', NULL, NULL, ${billing_price_cents}, '${billing_currency}', ${billing_period_days},
       LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
WHERE NOT EXISTS (SELECT 1 FROM billing_plans WHERE tier = 'PRO' AND deleted_at IS NULL);


-- 2. Los límites de cada plan
CREATE TABLE IF NOT EXISTS billing_plan_limits (
    plan_id      UUID NOT NULL REFERENCES billing_plans (id),
    feature      VARCHAR(40) NOT NULL,
    limit_value  INTEGER NOT NULL CHECK (limit_value > 0),
    PRIMARY KEY (plan_id, feature)
);

INSERT INTO billing_plan_limits (plan_id, feature, limit_value)
SELECT p.id, 'MAX_ACTIVE_EVENTS', ${billing_free_max_active_events}
FROM billing_plans p
WHERE p.tier = 'FREE' AND p.deleted_at IS NULL
ON CONFLICT (plan_id, feature) DO NOTHING;

INSERT INTO billing_plan_limits (plan_id, feature, limit_value)
SELECT p.id, 'MAX_TEAMS_PER_EVENT', ${billing_free_max_teams_per_event}
FROM billing_plans p
WHERE p.tier = 'FREE' AND p.deleted_at IS NULL
ON CONFLICT (plan_id, feature) DO NOTHING;


-- 3. «Mi plan» no es del propietario
ALTER TABLE menu ADD COLUMN IF NOT EXISTS organization_only BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE menu
SET organization_only = TRUE,
    updated_at = LOCALTIMESTAMP(0)
WHERE deleted_at IS NULL
  AND organization_only = FALSE
  AND url = '/my-plan';
