-- =====================================================================================================================
-- V48 · Pagos manuales: la nota del pago
--
-- El cobro automático (Payphone) se quitó hasta contratar una pasarela: ahora el organizador paga a mano (transferencia o
-- efectivo) y el propietario registra el pago en «Pagos y planes». Ese pago guarda una nota (nº de comprobante, quién
-- entregó el efectivo...), así que `payments` gana la columna `note`. Los pagos que ya existen la dejan en null.
--
-- Es idempotente (IF NOT EXISTS), como las anteriores.
-- =====================================================================================================================

ALTER TABLE payments ADD COLUMN IF NOT EXISTS note VARCHAR(300);
