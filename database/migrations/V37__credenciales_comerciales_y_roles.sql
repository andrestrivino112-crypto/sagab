-- SAGAB V37 - credenciales de activacion comerciales y endurecimiento de roles.
--
-- Esta migracion se ejecuta DESPUES de baselinar explícitamente una instalacion
-- heredada verificada en la version 36. Flyway aporta la transaccion y su lock
-- de historial; el advisory lock protege tambien una ejecucion manual accidental.

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:migracion:37_credenciales_comerciales_y_roles', 0)
);

DO $preflight$
DECLARE
    v_owner RECORD;
    v_migrador RECORD;
BEGIN
    SELECT rolcanlogin, rolsuper, rolcreatedb, rolcreaterole,
           rolreplication, rolbypassrls
      INTO v_owner
      FROM pg_roles
     WHERE rolname = 'sagab_owner';
    SELECT rolcanlogin, rolsuper, rolcreatedb, rolcreaterole,
           rolreplication, rolbypassrls
      INTO v_migrador
      FROM pg_roles
     WHERE rolname = 'sagab_migrator';

    IF v_owner.rolcanlogin IS DISTINCT FROM false
       OR v_owner.rolsuper IS DISTINCT FROM false
       OR v_owner.rolcreatedb IS DISTINCT FROM false
       OR v_owner.rolcreaterole IS DISTINCT FROM false
       OR v_owner.rolreplication IS DISTINCT FROM false
       OR v_owner.rolbypassrls IS DISTINCT FROM false THEN
        RAISE EXCEPTION
            'Ejecute provision-roles.sql: sagab_owner NOLOGIN no esta preparado';
    END IF;
    IF session_user <> 'sagab_migrator'
       OR v_migrador.rolcanlogin IS DISTINCT FROM true
       OR v_migrador.rolsuper IS DISTINCT FROM false
       OR v_migrador.rolcreatedb IS DISTINCT FROM false
       OR v_migrador.rolcreaterole IS DISTINCT FROM false
       OR v_migrador.rolreplication IS DISTINCT FROM false
       OR v_migrador.rolbypassrls IS DISTINCT FROM false
       OR NOT pg_has_role(session_user, 'sagab_owner', 'MEMBER') THEN
        RAISE EXCEPTION
            'Flyway debe conectarse como sagab_migrator no privilegiado, miembro de sagab_owner';
    END IF;

    IF to_regclass('sagab.usuario') IS NULL
       OR to_regclass('sagab.usuario_rol') IS NULL
       OR to_regclass('sagab.rol') IS NULL
       OR to_regclass('sagab.refresh_token') IS NULL THEN
        RAISE EXCEPTION
            'No se puede aplicar V37: la base no corresponde al legado SAGAB v36.';
    END IF;

    IF pg_get_userbyid((SELECT nspowner FROM pg_namespace WHERE nspname = 'sagab'))
           <> 'sagab_owner'
       OR pg_get_userbyid((SELECT nspowner FROM pg_namespace WHERE nspname = 'auditoria'))
           <> 'sagab_owner'
       OR pg_get_userbyid((SELECT relowner FROM pg_class WHERE oid = 'sagab.usuario'::regclass))
           <> 'sagab_owner'
       OR pg_get_userbyid((SELECT relowner FROM pg_class WHERE oid = 'auditoria.registro_cambio'::regclass))
           <> 'sagab_owner' THEN
        RAISE EXCEPTION
            'Ejecute provision-roles.sql: la propiedad tecnica aun no pertenece a sagab_owner';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.usuario
        WHERE username IS NOT NULL
        GROUP BY lower(username)
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION
            'No se puede aplicar V37: existen usernames duplicados sin distinguir mayusculas.';
    END IF;
END
$preflight$;

SET LOCAL ROLE sagab_owner;

-- Admite hashes de credenciales futuros sin quedar atado a la longitud de BCrypt.
ALTER TABLE sagab.usuario
    ALTER COLUMN hash_password TYPE VARCHAR(255);

-- Un username no puede suplantar visualmente a otro cambiando solo mayusculas.
CREATE UNIQUE INDEX IF NOT EXISTS uq_usuario_username_lower
    ON sagab.usuario (lower(username))
    WHERE username IS NOT NULL;

DO $tipo_token$
DECLARE
    v_valores TEXT[];
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_type t
        JOIN pg_namespace n ON n.oid = t.typnamespace
        WHERE n.nspname = 'sagab'
          AND t.typname = 'tipo_token_credencial'
    ) THEN
        CREATE TYPE sagab.tipo_token_credencial
            AS ENUM ('ACTIVACION', 'RECUPERACION');
    ELSE
        SELECT array_agg(e.enumlabel ORDER BY e.enumsortorder)
          INTO v_valores
          FROM pg_enum e
          JOIN pg_type t ON t.oid = e.enumtypid
          JOIN pg_namespace n ON n.oid = t.typnamespace
         WHERE n.nspname = 'sagab'
           AND t.typname = 'tipo_token_credencial';

        IF v_valores IS DISTINCT FROM ARRAY['ACTIVACION', 'RECUPERACION']::TEXT[] THEN
            RAISE EXCEPTION
                'No se puede aplicar V37: tipo_token_credencial ya existe con otro contrato.';
        END IF;
    END IF;
END
$tipo_token$;

DO $tabla_token$
BEGIN
    IF to_regclass('sagab.token_credencial') IS NOT NULL THEN
        RAISE EXCEPTION
            'No se puede aplicar V37: token_credencial existe sin historial Flyway.';
    END IF;
END
$tabla_token$;

CREATE TABLE sagab.token_credencial (
    id_token             BIGSERIAL PRIMARY KEY,
    id_usuario           BIGINT NOT NULL
                         REFERENCES sagab.usuario(id_usuario) ON DELETE CASCADE,
    tipo                 sagab.tipo_token_credencial NOT NULL,
    token_hash           CHAR(64) NOT NULL UNIQUE,
    expira_en            TIMESTAMPTZ NOT NULL,
    usado_en             TIMESTAMPTZ,
    revocado_en          TIMESTAMPTZ,
    creado_por           BIGINT
                         REFERENCES sagab.usuario(id_usuario) ON DELETE SET NULL,
    destino_enmascarado  VARCHAR(180),
    envio_estado         VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    intentos_envio       SMALLINT NOT NULL DEFAULT 0,
    ultimo_error_en      TIMESTAMPTZ,
    creado_en            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_token_credencial_hash
        CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_token_credencial_vigencia
        CHECK (expira_en > creado_en),
    CONSTRAINT ck_token_credencial_cierre
        CHECK (NOT (usado_en IS NOT NULL AND revocado_en IS NOT NULL)),
    CONSTRAINT ck_token_credencial_fechas
        CHECK ((usado_en IS NULL OR usado_en >= creado_en)
           AND (revocado_en IS NULL OR revocado_en >= creado_en)),
    CONSTRAINT ck_token_credencial_envio_estado
        CHECK (envio_estado IN ('PENDIENTE', 'ENVIADO', 'FALLIDO')),
    CONSTRAINT ck_token_credencial_intentos
        CHECK (intentos_envio BETWEEN 0 AND 20)
);

CREATE UNIQUE INDEX uq_token_credencial_activo_usuario_tipo
    ON sagab.token_credencial (id_usuario, tipo)
    WHERE usado_en IS NULL AND revocado_en IS NULL;

CREATE INDEX idx_token_credencial_expira_activo
    ON sagab.token_credencial (expira_en)
    WHERE usado_en IS NULL AND revocado_en IS NULL;

COMMENT ON TABLE sagab.token_credencial IS
    'Tokens opacos de activacion/recuperacion. Solo se persiste SHA-256 hexadecimal, nunca el token.';
COMMENT ON COLUMN sagab.token_credencial.destino_enmascarado IS
    'Destino redactado para soporte; nunca guardar el correo o telefono completo.';

-- El backend necesita emitir, consultar y cerrar tokens, pero no borrarlos ni
-- alterar su estructura. La purga queda reservada al rol de mantenimiento.
REVOKE ALL ON TABLE sagab.token_credencial FROM PUBLIC;
REVOKE ALL ON SEQUENCE sagab.token_credencial_id_token_seq FROM PUBLIC;
REVOKE ALL ON TABLE sagab.token_credencial FROM sagab_app;
REVOKE ALL ON SEQUENCE sagab.token_credencial_id_token_seq FROM sagab_app;
GRANT SELECT, INSERT, UPDATE ON TABLE sagab.token_credencial TO sagab_app;
GRANT USAGE, SELECT ON SEQUENCE sagab.token_credencial_id_token_seq TO sagab_app;
GRANT SELECT ON TABLE sagab.token_credencial TO sagab_owner;

-- Neutraliza solo las dos credenciales exactas distribuidas por la migracion
-- heredada 31. Una cuenta que ya cambio su hash no coincide y no se altera.
WITH semillas(username, email, hash_password) AS (
    VALUES
        ('triviño'::VARCHAR(40),
         'trivino.superadmin@bellini.edu.ec'::VARCHAR(120),
         '$2y$12$buFQn5mDzx2s8ZTx/ziMbeTyHqziZla9Wl7.mO838O//3DiPRkF6S'::VARCHAR(255)),
        ('rea'::VARCHAR(40),
         'rea.superadmin@bellini.edu.ec'::VARCHAR(120),
         '$2y$12$8N7AHG7GJfWsh9SgPX5BROOUru935yAd5fon2cgBYjPh9AcB7CSL.'::VARCHAR(255))
), neutralizadas AS (
    UPDATE sagab.usuario u
       SET estado = 'INACTIVO',
           bloqueado_hasta = NULL,
           intentos_fallidos = 0,
           debe_cambiar_clave = true,
           auth_version = auth_version + 1
      FROM semillas s
     WHERE u.username = s.username
       AND u.email = s.email
       AND u.hash_password = s.hash_password
       AND u.eliminada_en IS NULL
    RETURNING u.id_usuario
)
UPDATE sagab.refresh_token rt
   SET revocado = true
  FROM neutralizadas n
 WHERE rt.id_usuario = n.id_usuario
   AND rt.revocado = false;

-- Son roles de grupo. Un operador debe crear logins individuales, rotables y
-- auditables que hereden uno de ellos; el repositorio no distribuye passwords.
-- Flyway crea su historial como sagab_migrator. Volvemos al rol de sesión para
-- que el REVOKE global pueda administrar tanto esa tabla como los objetos que
-- pertenecen a sagab_owner (el migrador es miembro explícito del owner).
RESET ROLE;
DO $roles_auxiliares$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sagab_readonly') THEN
        -- El grant heredado de V04 incluia hashes, cedulas, salud y finanzas.
        -- Hasta que exista un contrato de vistas sanitizadas, reportería parte
        -- de cero privilegios y un login individual no puede heredar datos.
        REVOKE ALL ON ALL TABLES IN SCHEMA sagab FROM sagab_readonly;
        REVOKE ALL ON ALL SEQUENCES IN SCHEMA sagab FROM sagab_readonly;
        REVOKE USAGE ON SCHEMA sagab FROM sagab_readonly;

        ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA sagab
            REVOKE SELECT ON TABLES FROM sagab_readonly;
    END IF;
END
$roles_auxiliares$;
