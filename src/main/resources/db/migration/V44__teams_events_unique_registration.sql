-- =====================================================================================================================
-- V44 · Un equipo solo se inscribe una vez en cada evento
--
-- La inscripción (`teams_events`) no tenía ninguna restricción: el mismo equipo podía inscribirse dos veces en un evento y
-- el duplicado entraba dos veces al calendario y a las posiciones. El servicio ahora lo rechaza (`TEAM_ALREADY_REGISTERED`),
-- y esta migración lo garantiza también en la base, que es lo único que frena a dos peticiones simultáneas.
--
-- Pasos:
--   1. Las inscripciones duplicadas que ya existan se dan de baja (borrado lógico, como `DELETE /teams-events/{id}`):
--      queda la que el campeonato ya usó (la que tiene grupo o siembra) y, entre iguales, la más antigua. Los partidos no
--      se tocan: guardan el id del equipo, no el de la inscripción.
--   2. Índice único parcial: los enlaces dados de baja no cuentan, así que un equipo que salió puede volver a inscribirse
--      (igual que `uq_events_sport_complexes_active`).
--
-- Es idempotente: sin duplicados el paso 1 no cambia nada y el índice se crea una sola vez.
-- =====================================================================================================================


-- 1. Dar de baja las inscripciones repetidas
WITH ranked AS (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY team_id, event_id
               ORDER BY (group_number IS NULL AND seed IS NULL), created_at, id
           ) AS position
    FROM teams_events
    WHERE deleted_at IS NULL
      AND team_id IS NOT NULL
      AND event_id IS NOT NULL
)
UPDATE teams_events
SET deleted_at = LOCALTIMESTAMP(0),
    updated_at = LOCALTIMESTAMP(0)
WHERE id IN (SELECT id FROM ranked WHERE position > 1);


-- 2. Un equipo una sola vez por evento
CREATE UNIQUE INDEX IF NOT EXISTS uq_teams_events_active
    ON teams_events (event_id, team_id)
    WHERE deleted_at IS NULL;
