-- =====================================================================================================================
-- V46 · Planes y cobros: Gratis o Pro por organización, con prueba inicial y pago dentro de la app
--
-- El cliente que paga es la organización (el organizador). Cada una tiene UNA suscripción:
--
--   · `trial_ends_at`  hasta cuándo dura su prueba (todo habilitado). Se siembra a las organizaciones que ya existen.
--   · `paid_until`     hasta cuándo cubren los pagos que hizo (null = nunca pagó).
--   · `access_override` lo que el propietario fuerza a mano: NONE (manda la fecha), FORCE_PRO o FORCE_FREE.
--
-- El plan que de verdad rige se calcula en cada consulta comparando la hora actual con esas fechas (nunca se guarda:
-- así no puede quedar desactualizado), ver `SubscriptionAccess`.
--
-- `payments` guarda cada intento de cobro. `client_transaction_id` es el identificador que el comercio le manda a la
-- pasarela y lo que identifica el pago al volver: es único.
--
-- También crea las dos pantallas: «Pagos y planes» (solo el propietario) y «Mi plan» (el Administrador de cada cliente).
--
-- Es idempotente (IF NOT EXISTS / NOT EXISTS), como las anteriores.
--
-- Placeholders de Flyway (se definen en application.properties):
--   ${owner_role_id}          UUID del rol Propietario.
--   ${admin_role_id}          UUID del rol Administrador.
--   ${billing_trial_months}   meses de prueba que reciben las organizaciones que ya existen (app.billing.trial-months).
-- =====================================================================================================================


-- 1. Una suscripción por organización
CREATE TABLE IF NOT EXISTS organization_subscriptions (
    id               UUID PRIMARY KEY,
    organization_id  UUID NOT NULL,
    trial_ends_at    TIMESTAMP(6) NOT NULL,
    paid_until       TIMESTAMP(6),
    access_override  VARCHAR(20) NOT NULL DEFAULT 'NONE',
    override_note    VARCHAR(500),
    created_by       UUID,
    created_at       TIMESTAMP(6) NOT NULL,
    updated_by       UUID,
    updated_at       TIMESTAMP(6),
    deleted_by       UUID,
    deleted_at       TIMESTAMP(6)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_organization_subscriptions_organization
    ON organization_subscriptions (organization_id) WHERE deleted_at IS NULL;


-- 2. Cada intento de cobro
CREATE TABLE IF NOT EXISTS payments (
    id                       UUID PRIMARY KEY,
    organization_id          UUID NOT NULL,
    amount_cents             INTEGER NOT NULL,
    currency                 VARCHAR(3) NOT NULL,
    period_days              INTEGER NOT NULL,
    status                   VARCHAR(20) NOT NULL,
    provider                 VARCHAR(20) NOT NULL,
    client_transaction_id    VARCHAR(50) NOT NULL,
    provider_payment_id      VARCHAR(100),
    provider_transaction_id  VARCHAR(100),
    failure_reason           VARCHAR(300),
    paid_at                  TIMESTAMP(6),
    created_by               UUID,
    created_at               TIMESTAMP(6) NOT NULL,
    updated_by               UUID,
    updated_at               TIMESTAMP(6),
    deleted_by               UUID,
    deleted_at               TIMESTAMP(6)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_client_transaction ON payments (client_transaction_id);
CREATE INDEX IF NOT EXISTS idx_payments_organization_created ON payments (organization_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payments_status_created ON payments (status, created_at);


-- 3. Las organizaciones que ya existen empiezan su prueba hoy
INSERT INTO organization_subscriptions (id, organization_id, trial_ends_at, access_override, created_at, updated_at)
SELECT gen_random_uuid(), o.id, LOCALTIMESTAMP(0) + (${billing_trial_months} * INTERVAL '1 month'), 'NONE',
       LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
FROM organizations o
WHERE o.deleted_at IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM organization_subscriptions s WHERE s.organization_id = o.id AND s.deleted_at IS NULL
  );


-- 4. «Pagos y planes»: la ve solo el propietario, dentro de «Plataforma»
INSERT INTO menu (id, name, description, name_translation_key, description_translation_key, icon, url,
                  nav_order, "order", is_active, owner_only, is_system, id_parent_menu, created_at, updated_at)
SELECT gen_random_uuid(), 'Pagos y planes', 'Plan y pagos de cada organización, y activarlos o desactivarlos a mano',
       'menu.admin.billing', 'menu.admin.billing_description', 'cilCreditCard', '/billing',
       NULL, COALESCE((SELECT MAX(sibling."order") + 1 FROM menu sibling
                       WHERE sibling.id_parent_menu = platform_group.id AND sibling.deleted_at IS NULL), 0),
       true, true, false, platform_group.id, LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
FROM menu platform_group
WHERE platform_group.name = 'Plataforma'
  AND platform_group.url IS NULL
  AND platform_group.deleted_at IS NULL
  AND NOT EXISTS (SELECT 1 FROM menu m WHERE m.url = '/billing' AND m.deleted_at IS NULL);

INSERT INTO roles_menu (id, id_role, id_menu, visible, can_read, can_creat, can_update, can_delete,
                        created_at, updated_at)
SELECT gen_random_uuid(), '${owner_role_id}'::uuid, m.id, true, true, true, true, true,
       LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
FROM menu m
WHERE m.url = '/billing'
  AND m.deleted_at IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM roles_menu rm
      WHERE rm.id_role = '${owner_role_id}'::uuid AND rm.id_menu = m.id AND rm.deleted_at IS NULL
  );


-- 5. «Mi plan»: la ve el Administrador de cada cliente (el propietario no tiene organización, no la necesita)
INSERT INTO menu (id, name, description, name_translation_key, description_translation_key, icon, url,
                  nav_order, "order", is_active, owner_only, is_system, id_parent_menu, created_at, updated_at)
SELECT gen_random_uuid(), 'Mi plan', 'Tu plan, cuántos días te quedan y el pago para pasar a Pro',
       'menu.admin.my_plan', 'menu.admin.my_plan_description', 'cilWallet', '/my-plan',
       NULL, COALESCE((SELECT MAX(sibling."order") + 1 FROM menu sibling
                       WHERE sibling.id_parent_menu IS NULL AND sibling.deleted_at IS NULL), 0),
       true, false, false, NULL, LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
WHERE NOT EXISTS (SELECT 1 FROM menu m WHERE m.url = '/my-plan' AND m.deleted_at IS NULL);

INSERT INTO roles_menu (id, id_role, id_menu, visible, can_read, can_creat, can_update, can_delete,
                        created_at, updated_at)
SELECT gen_random_uuid(), '${admin_role_id}'::uuid, m.id, true, true, true, true, true,
       LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
FROM menu m
WHERE m.url = '/my-plan'
  AND m.deleted_at IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM roles_menu rm
      WHERE rm.id_role = '${admin_role_id}'::uuid AND rm.id_menu = m.id AND rm.deleted_at IS NULL
  );
