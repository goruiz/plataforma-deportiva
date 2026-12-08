-- =====================================================================================================================
-- R · Primer propietario de la plataforma
--
-- Sin ningún propietario nadie entra al panel ni puede crear organizaciones, y las cuentas demo (V1 y V5) solo existen
-- con `seed_demo_users = true`, es decir, nunca en producción. Esta migración crea al primer propietario con lo que el
-- operador configura al desplegar, sin dejar ninguna contraseña en el repositorio:
--
--   APP_BOOTSTRAP_OWNER_EMAIL          correo de la cuenta (se guarda en minúsculas; sin comillas simples)
--   APP_BOOTSTRAP_OWNER_PASSWORD_HASH  hash BCrypt de su contraseña, nunca la contraseña en claro
--                                      (p. ej. `htpasswd -bnBC 10 "" 'la-contraseña' | tr -d ':\n'`)
--
-- Es una migración REPETIBLE (`R__`) a propósito: Flyway calcula su checksum con los placeholders ya sustituidos, así que
-- se vuelve a aplicar sola cuando cambia el correo o el hash. Una versionada (`V`) correría una única vez, y si ese primer
-- arranque ocurriera sin las variables, quedaría aplicada sin haber creado a nadie.
--
--   · Sin variables (desarrollo, o una plataforma que ya tiene propietario) no hace nada.
--   · Si ya hay un propietario activo tampoco hace nada, tengan lo que tengan las variables: reaplicarla no cambia nada.
--   · Si solo se configura una de las dos, o el correo no parece un correo, o el hash no es BCrypt, el arranque falla con
--     un mensaje que lo explica: es preferible a descubrir después que nadie puede entrar.
--   · Si el correo ya pertenece a una cuenta, también falla: el propietario es una cuenta nueva y propia, no se asciende a
--     una existente por un error al escribir el correo.
--
-- La cuenta nace con el correo verificado y sin organización (es del propietario). Su contraseña se cambia desde el perfil
-- del panel.
--
-- POR QUÉ UN PASO APARTE PARA LEER LOS PLACEHOLDERS: Flyway no sustituye un placeholder que esté dentro de un texto entre
-- dólares (`DO $$ ... $$`, `$v$ ... $v$`), y la validación necesita PL/pgSQL (verificado contra la base: el bloque
-- recibía el nombre del placeholder en vez de su valor). Los tres valores se leen en una sentencia normal, entre comillas
-- simples como en las demás migraciones, a una tabla temporal que el bloque lee. Por eso el correo no puede llevar una
-- comilla simple: rompería esa sentencia y el arranque fallaría. Ojo: Flyway también sustituye en los comentarios, así que
-- aquí no se escribe nada con la forma de un placeholder que no exista.
--
-- Placeholders de Flyway (se definen en application*.properties):
--   ${owner_role_id}                   UUID del rol Propietario; es el mismo app.security.owner-role-id.
--   ${initial_owner_email}             app.bootstrap.owner-email, vacío por defecto.
--   ${initial_owner_password_hash}     app.bootstrap.owner-password-hash, vacío por defecto.
-- =====================================================================================================================

CREATE TEMP TABLE initial_owner_config ON COMMIT DROP AS
SELECT lower(btrim('${initial_owner_email}'))    AS email,
       btrim('${initial_owner_password_hash}')   AS password_hash,
       '${owner_role_id}'::uuid                  AS owner_role_id;

DO $owner$
DECLARE
    config  RECORD;
BEGIN
    SELECT * INTO config FROM initial_owner_config;

    IF config.email = '' AND config.password_hash = '' THEN
        RETURN;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM users_roles assignment
        JOIN users account ON account.id = assignment.id_user
        WHERE assignment.id_role = config.owner_role_id
          AND assignment.deleted_at IS NULL
          AND account.deleted_at IS NULL
    ) THEN
        RETURN;
    END IF;

    IF config.email = '' OR config.password_hash = '' THEN
        RAISE EXCEPTION 'Primer propietario: configure a la vez app.bootstrap.owner-email y app.bootstrap.owner-password-hash';
    END IF;
    IF config.email !~ '^[^@[:space:]]+@[^@[:space:]]+$' THEN
        RAISE EXCEPTION 'Primer propietario: app.bootstrap.owner-email no es un correo válido';
    END IF;
    IF config.password_hash !~ '^[$]2[aby][$][0-9]{2}[$][./A-Za-z0-9]{53}$' THEN
        RAISE EXCEPTION 'Primer propietario: app.bootstrap.owner-password-hash debe ser un hash BCrypt, no la contraseña en claro';
    END IF;
    IF EXISTS (SELECT 1 FROM users WHERE lower(email) = config.email) THEN
        RAISE EXCEPTION 'Primer propietario: el correo ya pertenece a una cuenta; use un correo nuevo para el propietario';
    END IF;

    WITH new_owner AS (
        INSERT INTO users (id, first_name, last_name, email, username, password, email_verified_at, created_at, updated_at)
        VALUES (gen_random_uuid(), 'Propietario', 'Plataforma', config.email, split_part(config.email, '@', 1),
                config.password_hash, LOCALTIMESTAMP(0), LOCALTIMESTAMP(0), LOCALTIMESTAMP(0))
        RETURNING id
    )
    INSERT INTO users_roles (id, id_user, id_role, created_at, updated_at)
    SELECT gen_random_uuid(), new_owner.id, config.owner_role_id, LOCALTIMESTAMP(0), LOCALTIMESTAMP(0)
    FROM new_owner;
END
$owner$;
