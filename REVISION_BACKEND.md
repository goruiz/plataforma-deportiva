# Revisión del backend (2026-11-29)

Revisión de solo lectura hecha con 7 revisiones paralelas (matches ×2, users+shared, players/teams/events/orgs, menu/courts/complexes/holidays, migraciones+config+tests, auditoría transversal). Los hallazgos de seguridad marcados con ✔ los verifiqué directamente en el código; el resto proviene de los informes y algunos quedan "a verificar".

## Estado de la corrección (2026-11-29)

**Punto 1 (Seguridad): corregido.** Los 14 ítems tienen su cambio y su test; `mvn test`: 1305 tests, 1304 en verde. El único que falla, `BackendApplicationTests.contextLoads`, **ya fallaba en el commit limpio** (la configuración de test no define `spring.mail.*`, así que no hay `JavaMailSender`). Pendiente de tu parte: **rotar la clave de correo** (ítem 6: está en el historial git; el valor ya no está en el código) y poner `SPRING_PROFILES_ACTIVE=prd`, `APP_CORS_ORIGINS` y `APP_FRONTEND_URL` en el servidor. Los puntos 2 a 6 siguen sin tocar.

| Ítem | Qué se hizo |
|---|---|
| 1 | `/match-details` solo administradores (clase) |
| 2 | Cambiar o recuperar la contraseña cierra las sesiones (`UsersEntity.closeOpenSessions()`); el cambio responde un token nuevo y Angular y Flutter lo guardan |
| 3 | `GlobalException` registra los 500 con traza y responde un texto genérico; handlers de cuerpo ilegible, método, tipo de contenido y ruta inexistente |
| 4 | Los 6 `/hard` sin protección exigen administrador; `EndpointAuthorizationTest` impide que vuelva a pasar |
| 5 | Sin perfil por defecto: la configuración base es la segura (sin demo, sin Swagger, sin CORS) y `dev`/`local` activan lo de desarrollo |
| 6 | El código ya no contiene el valor; **rotarlo sigue siendo tuyo** |
| 7 | `GET /menu`, `/roles-menu` solo propietario; `GET /users-roles` solo administradores |
| 8 | Rate limiter por `app.rate-limit.*`, IP real vía Tomcat, limpieza de inactivos, registros y reset cubiertos, 429 con `ApiResponse` |
| 9 | `JwtService` sin volcar entidades, un solo parseo, `JwtProperties` valida el secreto al arrancar, claims en `JwtClaims` |
| 10 | Cambiar roles, mover de organización o suspender una organización cierra las sesiones afectadas |
| 11 | Email normalizado en altas y ediciones del panel, `updateUser` transaccional, el email nuevo deja de estar verificado |
| 12 | Invitaciones escapan HTML; el correo de reinicio sale en segundo plano; el enlace web se arma en un solo sitio |
| 13 | El log ya no lleva el email; la contraseña del registro tiene máximo (`PasswordPolicy`) |
| 14 | Los eventos de partido toman un bloqueo del partido y son transaccionales |

**Qué cambia en tu día a día**: tu `backend/.env` ahora lleva `spring.profiles.active=dev` (lo añadí yo; sin él el arranque local falla por falta de CORS). Cambiar la contraseña con un cliente viejo que ignore el token nuevo cierra su sesión en la siguiente petición.

## Veredicto por criterio

| Criterio | Estado |
|---|---|
| Controllers delgados, sin entidades JPA en respuestas | Se aplica siempre (0 violaciones) |
| Servicios solo conocen `I<Noun>Repository` | Se aplica siempre |
| `domain` no depende de application/presentation | Casi siempre (solo listeners JPA de `shared`) |
| `application` depende solo de `domain` | **No se aplica**: 333 imports de `presentation` en 111 archivos |
| Aislamiento entre módulos | **No se aplica**: 141 imports cruzados, 5 ciclos, ~58 usos de repositorios ajenos |
| Nada quemado | Casi siempre, con excepciones sistémicas |
| Métodos cortos y reutilizables | Casi siempre (ninguno >40 líneas); el problema son 10 clases grandes |
| Transacciones coherentes | **No**: 33 escrituras sin `@Transactional`, 56 lecturas sin `readOnly` |
| Basura / código muerto | Poca (9 imports sin usar, 0 código comentado), pero hay carpetas y endpoints muertos |

## 1. Seguridad (urgente)

1. ✔ `/match-details` sin ninguna autorización: cualquier cuenta autenticada (incluida la app móvil) crea, edita y borra físicamente. Es código legado no usado por el frontend. (`MatchDetailsController`, `MatchDetailsService`)
2. ✔ `changePassword` y `resetPassword` no tocan `tokens_valid_after` (`UsersAuthService:357,402`): un JWT robado sigue válido hasta 24 h. El mecanismo ya existe en `AccountSuspensionService`.
3. ✔ `GlobalException` no tiene logger y devuelve `ex.getMessage()` en los 500 (filtra internos, errores invisibles). JSON malformado, método no soportado y ruta inexistente caen como 500. `DataIntegrityViolation` → 409 cubre también NOT NULL y FK.
4. ✔ Los `DELETE /{id}/hard` de `teams`, `events` y `teams-events` no tienen `@PreAuthorize` (basta ser creador). Hay 8 endpoints `/hard` en total; el frontend no usa ninguno; en `teams` dejan huérfanos por falta de FK.
5. ✔ `spring.profiles.active=dev` fijo en `application.properties` y `seed_demo_users=true` por defecto (solo `prd` lo apaga). Si producción no define `SPRING_PROFILES_ACTIVE=prd`: Swagger abierto, CORS localhost y cuentas demo. La contraseña de las dos cuentas de `V1` está en un comentario del SQL (`V1:567-568`).
6. ✔ (parcial) El commit `b0967a5` añadió `spring.mail.password` con un valor de 19 caracteres al historial. No se imprimió; si era real, rotarlo (también JWT y BD si el repo se comparte).
7. `GET /menu`, `/menu/{id}`, `/roles-menu` sin `@PreAuthorize`: cualquier JWT lee el árbol completo y las asignaciones de todos los roles.
8. `LoginRateLimiterFilter`: confía en `X-Forwarded-For`/`X-Real-IP`, el mapa `buckets` crece sin límite, no cubre registros (`/users/auth/register`, `/players/auth/register`) ni `reset-password`; límites y rutas quemados; el 429 no usa `ApiResponse`.
9. `JwtService.generateToken(Object entity…)` serializa toda la `UsersEntity` en claims (lista negra) en el token de registro. Cada petición parsea/verifica el JWT 3 veces. `jwt.secret` sin validar longitud.
10. `admin`, `platformOwner` y `organizationId` viajan en el JWT (24 h): quitar un rol o mover de organización no surte efecto hasta que caduque.
11. `UsersManagementService.createUser/updateUser` no normalizan el email (una cuenta con mayúsculas no puede iniciar sesión); `updateUser` sin `@Transactional`.
12. `EmailService`: HTML sin escapar en 2 plantillas (invitaciones), envío síncrono en el hilo de la petición, diferencia de tiempo observable en `forgot-password`.
13. `UsersAuthService:155` registra el email en WARN (PII). `RegisterRequest` sin máximo de contraseña (BCrypt >72 bytes).
14. `MatchEventsService.create/update` sin transacción ni bloqueo: el límite de cambios (`maxSubstitutions`) es check-then-insert, dos peticiones simultáneas lo superan.

## 2. Reglas del proyecto incumplidas

### Estados / tipos como String aunque el enum existe
- `MatchesService:187-231` (`"POSTPONED"`, `"SCHEDULED"`, `Set.of("COMPLETED","SUSPENDED")`…), `MatchMapper:21`, `MatchesEntity:31`, `PlayersEntity:43` (`"ACTIVE"`), `TeamInvitationsEntity:29` (`"PENDING"`), `CategoryRequirements:24`. Total: 14 literales fuera de enums.
- `MatchesEntity.status`, `MatchEventsEntity.eventType`, `MatchAttendancesEntity.status` son `String`; `MatchDisputesEntity` ya usa accesores con enum (inconsistente).
- `EventsEntity.status`, `UpdateEventRequest.status`, `UpdatePlayerRequest.status` aceptan cualquier texto; `UpdatePlayerStatusRequest` con regex `"ACTIVE|INACTIVE"` y sin enum `PlayerStatus`; `UpdateMatchRequest.status` y `UpdateAttendanceRequest.status` sin validar contra enum.
- `StandingsService:396-397,433`: decide "liga" por el NOMBRE editable del tipo de evento (prohibido por el CLAUDE.md) y usa `"Unknown"` quemado.
- `MatchDisputesEntity.getStatus()` devuelve `OPEN` si el texto no se reconoce (oculta datos corruptos).

### Mensajes literales en inglés en vez de códigos
- 115 `EntityNotFoundException("… not found with id")`, 9 `DataIntegrityViolationException` lanzadas a mano, 8 `IllegalStateException` literales, 4 `AccessDenied`. En users+shared hay 37 mensajes literales. Los errores de negocio sí usan enums (`MatchError`, `CourtError`, `LoginError`…): el patrón correcto existe.
- `EventScheduleConfigService.buildWarning` devuelve prosa en inglés al usuario.

### Configuración dispersa
- 44 `@Value` en 26 archivos, 0 `@ConfigurationProperties`; 29 repiten el default dentro del código y en `application.properties` (`SettingsLimits`, `MenuService`, `CourtAvailabilityService`, `MatchAutoFinishJob`, `EmailService`, `ListQueryResolver`).
- `app.security.admin-role-id` aparece en 11 líneas; la comprobación "¿es admin?" está copiada en 5 servicios aunque `AdministratorRole` existe.
- Agrupar en: `app.security`, `app.jwt`, `app.mail`/`app.frontend`, `app.pagination`, `app.cors`, `app.rate-limit`, `app.people`, `app.accounts`.
- `EmailService`: HTML, marca, color `#1976D2`, rutas de enlaces y recorte de `frontendUrl` (×3) en el Java, solo en español. Mover a plantillas + `MessageSource` + un `EmailLinks`.
- En `prd`, `app.frontend.url` y `app.mobile.deep-link-scheme` no se sobrescriben: los enlaces de correo apuntarían a `localhost:5021`. CORS de prd fijo a dominios literales.
- `"_DELETED_"` quemado en 8 entidades y como regex en `DeletedNameTag`; 19 constantes `*_FIELD` locales (`"homeScore"` en 3 clases); claves de claims literales (12) fuera de `JwtClaims`; `MAX_SEARCH_YEARS=5`, `PLAYER_NAME_MAX_LENGTH=100`, `MAX_JOIN_CODE_ATTEMPTS=5`, `HolidaysEntity.MAX_DAYS_AFTER_START=365`, `ScheduleRules` (`/ 60`), `@Size` repetidos en ~30 requests.
- `default-event-type-id` (UUID) y role ids con valor real por defecto en `application.properties`; el `UUID.fromString` en caliente (`EventsService:61,134`) da 500 si está mal puesto. Ninguna migración siembra ese tipo de evento: en una BD nueva, los eventos del panel no aparecen en Flutter.

## 3. Arquitectura

- **application → presentation**: servicios reciben/devuelven Request/Response (333 imports, 111 archivos). `ARCHITECTURE.md` lo describe como convención pero contradice la regla escrita. Peor caso: `CourtAvailabilityService:128` consume `MatchResponse`; `PlayersService:35` importa `users.presentation.requests.RegisterRequest`.
- **application → infraestructura concreta**: `EmailService`, `JwtService` sin puerto; `PlatformOwnerRole`/`AdministratorRole`/`TeamManagerRole` (11 imports, 3 de `menu`); `CurrentCaller`/`CurrentTenant`/`CreatorAccess`.
- **Ciclos**: events↔matches (35 imports), users↔players, events↔teams, courts↔sportcomplexes, users↔organizations; transitivo events→matches→players→events. `matches` usa repos de events/players/teams y `players.application.services.PlayerEligibilityPolicy` concreto.
- **shared → modules**: 1 (`JwtAuthenticationFilter:3` → `AuthenticatedUser`). `domain → shared.infraestructure`: 8 entidades importan `OrganizationOwnerListener`; `BaseEntity` usa un localizador estático (`ApplicationContextProvider`).
- **Clases grandes** (dependencias): `UsersAuthService` 15 (426 líneas, 9 responsabilidades), `PlayersService` 13 (499), `EventScheduleConfigService` 11 (446), `MatchDisputesService` 10, `MatchesService` 10, `UsersManagementService` 10, `MenuService` (512, mezcla CRUD, validación, permisos de rol y visibilidad).
- **Duplicación que ya divergió**: `toMatchRef` en `StandingsService:460` y `ChampionshipService:239` (uno descarta los penales: tabla y campeonato pueden discrepar); `TeamRef` ×2; `seedsOfTeams` ×2; round-robin copiado en `EventScheduleConfigService:373-395` vs `engine/RoundRobinSchedule`; `escapeLikeWildcards` ×2; `parseX` ×4 en `AuditController`; armado de invitaciones en `PlayersService` (×2) y `TeamInvitationsService`.
- **Molde CRUD copiado** en courts/sportcomplexes/holidays (`findActiveOrThrow`, adaptadores, borrado). `SoftDeleteHelper` se usa en 8 servicios pero hay 18 sitios con `setDeletedAt` directo (Players, TeamsEvents, Permissions, EventsCategories, EventTypes, Courts, SportComplexes, RolesMenu, Matches…). `HasUniqueField` de Courts/SportComplexes/Players/EventTypes nunca se invoca. Imports `SoftDeleteHelper` sin usar en 4 servicios.
- **Basura versionada**: `src/main/java/.../Principios SOLID`, `documentation`, `modules/documentation` (texto, no código); `SelectEnv`, `inicio` (sin efecto); `.claude/settings.local.json`; 4 `new ObjectMapper()` sueltos; `JacksonConfig` probablemente muerto; `MatchDetailsService`/`ActionsService` (legado sin uso); `AuditFilter` ctor de 5 args sin usos; `IMenuRepository.existsByName` sin usos; `HolidaysEntity.appliesOn`; `CalendarPlanner.withoutCourts`.
- **Estructura**: `shared/infraestructure` (typo) vs `infrastructure`; `audit` sin `jpa/`; 14 clases helper en `services/` sin interfaz; 2 DTO fuera de su carpeta; 3 mappers manuales sin `@Mapper`.
- **Transacciones**: sin ninguna en `EventTypesService`, `EventsCategoriesService`, `ActionsService`, `MatchDetailsService`, `MatchEventsService`, `PermissionsService`, `RolesService`, `UsersRolesService`; escrituras sueltas en `MatchesService.create/update/validateResult`, `EventsService.delete`, `*.hardDelete`; `@Transactional` de clase sin `readOnly` en `EventScheduleConfigService` y `TeamsEventsService`; `RolesMenuService.create` sin transacción y sin impedir duplicados.
- **Concurrencia**: sin `@Version` en `MatchesEntity`; dos `generateMatches` concurrentes duplican el calendario; dos administradores pueden resolver la misma disputa a la vez.

## 4. Base de datos y rendimiento

- **Índices que faltan**: `matches(event_id)`, `matches(home_team_id)`, `matches(away_team_id)`, `matches(status, match_date)` (lo usa `MatchAutoFinishJob` cada 60 s), `match_events(match_id)`, `match_events(team_id)`, `teams_events(event_id, team_id)`, `team_invitations(email/team_id)`, `players`. `/audit` hace un `UNION ALL` de hasta 39 SELECT (×2: count y página) sin índices en `created_at/updated_at/deleted_at/*_by`.
- **Unicidad solo por consulta previa (carrera)**: `users.email`/`username` (solo índice no único; `players.email` sí es UNIQUE), equipo-evento (permite inscribir dos veces), `categories.name`, `events.name`, `event_formats.name`, `organizations.name`, `sport_complexes.name`, `courts(id_sport_complex,name)`, `menu.name/url`, `holidays`, `users_roles(id_user,id_role)`, `roles_menu (rol, menú)`. Proponer índices únicos parciales `WHERE deleted_at IS NULL`.
- **Sin CHECK** en columnas de estado/tipo (solo `chk_sport_complexes_coordinates`). **Sin FK** en `matches.*`, `match_events.*`, `teams.category_id`, `match_disputes.team_id`, `system_settings.organization_id`; el borrado de `users` es físico.
- **Listas sin paginar**: `GET /matches`, `/match-events`, `/match-details`, `/actions`, `/teams/stats`, `/matches/by-court/{id}`, `/teams/{id}/player-stats`, `GET /players` (filtra en memoria), y los `getAll` de teams, events, categorías, formatos, organizaciones y permisos.
- **N+1 / cargas completas**: `MatchDisputeRepository.countOpenByMatch()` trae las disputas de todos los partidos en cada `toResponse` (`MatchesService:373,381`; `CourtAvailabilityService:128`); `GET /courts` (select por complejo); `MatchesService:105-113` y `PlayerStatsService:157-165` (una consulta por membresía); `PlayerStatsService:68,119` O(jugadores×partidos); `EventScheduleConfigService:239-253` y `createScheduledMatch`/`discardMatches` un `save`/`delete` por partido; `EventsService.requireActiveSportComplexes` y `hasChampionshipMatches` (carga todos los partidos para un `anyMatch`); `MatchEventsService.countSubstitutionsOf` carga toda la cronología; `RolesMenuService` N `save()` en bucle; `MenuService.getForUser` 3 consultas por petición sin caché; `HolidaysService.validateNoClash` carga todos los feriados.
- **Bug de datos**: `CourtsService.update` (67-77) no actualiza `organizationId` al mover una cancha de complejo.
- **`TeamStatsJpaRepository`**: 7 consultas con `List<Object[]>` posicional y `ACTIVE_MATCH` inlineado ×7; sustituir por proyecciones `record`.
- **`EventScheduleConfigEntity`** guarda `playDays` y `blockedDates` como CSV en un String; `saveConfig` parsea a mano y un valor malo da `DateTimeParseException`/500.
- **Validación incompleta en requests (9)**: marcadores sin `@PositiveOrZero/@Max`, `minute` sin `@Max`, `notes` sin `@Size`, `SaveScheduleConfigRequest` con `startTime` String y `playDays` `List<String>`, `ReorderMenusRequest.menuIds` y `SaveRoleMenusRequest.menuIds` sin tope.
- **NPE potenciales** (a verificar): `MatchTimingService:174`, `EventScheduleConfigService:267`, `MatchRef:33,38`, `MatchEventsService:365,447`, `PlayerStatsService:94`.
- **Migraciones que se contradicen** (ya aplicadas, no editar): V23→V24, V26/V35→V42, V36→V39. `V43` oculta `/matches`, `/rankings` y `/reports` al panel mientras el CLAUDE.md del frontend aún las describe como pantallas del panel: confirmar si es intencional.
- **Tests**: ~1168 `@Test` en 113 archivos, casi todos unitarios con Mockito. Ninguna prueba de integración contra PostgreSQL (migraciones V1–V43 sobre BD vacía, `validate`, filtro de organización, índices parciales, SQL nativo de `AuditQuery`). `src/test/resources/application.properties` usa `ddl-auto=update` con Flyway apagado y `BackendApplicationTests` lee el `.env` real (puede modificar la BD de desarrollo). Sin tests: `JwtService`, `EmailService`, `GlobalException`, `SecurityConfig`, `UserDetailsServiceImpl`.
- **Config/pom**: `springdoc-openapi 2.8.8` con Spring Boot 4.0.6 (a verificar que Swagger funciona), `bucket4j-core 8.10.1` obsoleto y en memoria (no escala a varias instancias), `jackson-databind`/`jsr310` redundantes, elementos vacíos del initializr, sin actuator/healthcheck, sin pool Hikari ni `server.shutdown=graceful` ni `server.error.include-*`; `application-dev` y `application-local` idénticos.

## 5. Qué está bien

- Estructura Clean Architecture consistente en los 13 módulos; controllers delgados; sin entidades JPA en respuestas.
- Códigos de error de negocio como enums; `engine/` (calendario, campeonato) es lógica pura y testeable; `MenuTree` puro con tests.
- Recuperación de contraseña: token de 256 bits, solo se guarda el hash SHA-256, un solo uso, `FOR UPDATE`, respuesta genérica.
- Cierre de sesión real (`tokens_valid_after`) en suspensión; borrado de cuenta que elimina datos personales.
- `@PreAuthorize` centralizado en `AccessRules`; roles por id, no por nombre; filtro de organización de Hibernate con `TenantScopedJpaRepository`.
- `ddl-auto=validate`, Flyway como único dueño del esquema, secretos fuera del repo (`.env` ignorado), Swagger apagado en prd, CORS por lista, `open-in-view=false`.
- `settings` es el módulo más limpio; `PlayerResponseAssembler` evita N+1 por jugador; las búsquedas de eventos, usuarios, disputas y auditoría paginan en servidor.

## 6. Orden recomendado

1. Seguridad: autorizar o borrar `/match-details`; `@PreAuthorize` o eliminar los 8 `/hard`; invalidar tokens al cambiar/recuperar contraseña; registrar los 500 con mensaje genérico y añadir los handlers faltantes; perfil por defecto `prd` o `seed_demo_users=false`; proteger los GET de menú; rotar la clave de correo.
2. Una migración de índices y unicidades parciales (`WHERE deleted_at IS NULL`) más los CHECK/FK de bajo riesgo.
3. Estados como enum en las entidades; `NotFoundException.of(...)` con código; `@ConfigurationProperties` agrupadas; constantes compartidas.
4. Puertos en `domain` para romper los 5 ciclos y la dependencia de `menu`/`players` hacia `users`; dividir `UsersAuthService`, `PlayersService` y `MenuService`; unificar `toMatchRef`/round-robin.
5. Transacciones coherentes (`readOnly` en lecturas) y paginación de las listas que crecen.
6. Limpieza: borrar las 3 carpetas de texto, `SelectEnv`/`inicio`, el legado `match-details`/`actions`, imports sin usar y los 8 `/hard`; actualizar `ARCHITECTURE.md` (CORS ya no es `*`, `SoftDeleteHelper` lo usan 12 archivos, el documento lista 11 módulos y existen 13).

Limitaciones: no se leyeron línea a línea `KnockoutState`, `DoubleEliminationState`, `StandingsCalculator`, `TieResolver`, `PairingSearch`, `ChampionshipResponseMapper`, `MatchDisputeResponseAssembler` ni `TeamStatsCalculator`; no se ejecutaron los tests ni la aplicación.
