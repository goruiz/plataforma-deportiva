-- =====================================================================================================================
-- V45 · Se borran «Rankings» (/rankings) y «Reportes» (/reports) del menú
--
-- La V43 los dejó como `mobile_only` porque la app móvil aún los usaba, pero ya no son pantallas: la app los redirigía a
-- «Torneos» (las posiciones y los líderes de cada torneo viven en su detalle) y a «Equipo» (el balance del equipo vive en
-- «Rendimiento»), así que el jugador veía accesos repetidos. El panel tampoco los usa (la V43 los quitó de su menú: sus
-- partidos, posiciones, líderes y reportes se ven dentro de cada evento). Ningún rol los necesita ya, así que las dos
-- opciones dejan de existir para todos.
--
--   1. Se borran como lo hace `DELETE /menu/{id}`: borrado lógico, el nombre se libera y sus asignaciones de rol se quitan
--      (un rol no debe «ver» algo que ya no existe). Es lo mismo que hicieron la V19 con «Liga» y «Torneo», la V24 con
--      «Ligas» y la V42 con «Canchas».
--   2. El grupo «Resultados y estadísticas» se queda con «Partidos» (orden 0 desde la V24: no hay nada que renumerar) y su
--      descripción deja de nombrar lo que ya no tiene. Solo se cambia si aún es el texto que dejó la V24: una
--      descripción que el propietario escribió a mano no se toca.
--
-- Árbol resultante (lo demás no cambia):
--
--   Resultados y estadísticas   Partidos
--
-- Solo cambia el menú: los endpoints (`/events/{id}/standings`, `/events/{id}/player-stats`, `/teams/stats`,
-- `/users/report`…) siguen igual, porque los usan el detalle de cada evento y las estadísticas de equipos.
--
-- Se buscan por url y por nombre de grupo, nunca por id. Es idempotente: si ya no existen no toca nada, y una opción
-- borrada antes con esa url (su nombre ya lleva el sufijo `_DELETED_`) tampoco se toca.
-- =====================================================================================================================


-- 1. Primero sus asignaciones (se buscan a través de la opción, que aún no está borrada) y luego las opciones
UPDATE roles_menu assignment
SET deleted_at = LOCALTIMESTAMP(0),
    updated_at = LOCALTIMESTAMP(0)
FROM menu item
WHERE assignment.id_menu = item.id
  AND item.url IN ('/rankings', '/reports')
  AND item.deleted_at IS NULL
  AND assignment.deleted_at IS NULL;

UPDATE menu
SET name = name || '_DELETED_' || id::text,
    deleted_at = LOCALTIMESTAMP(0),
    updated_at = LOCALTIMESTAMP(0)
WHERE url IN ('/rankings', '/reports')
  AND deleted_at IS NULL;


-- 2. La descripción del grupo, si sigue siendo la que dejó la V24
UPDATE menu
SET description = 'Partidos y resultados de solo lectura',
    updated_at = LOCALTIMESTAMP(0)
WHERE name = 'Resultados y estadísticas'
  AND url IS NULL
  AND deleted_at IS NULL
  AND description = 'Partidos, rankings y reportes de solo lectura';
