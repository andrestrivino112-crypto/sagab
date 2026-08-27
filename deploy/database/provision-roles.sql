\set ON_ERROR_STOP on

-- Provisionamiento idempotente PREVIO a Flyway. Ejecutar conectado como el
-- superusuario local `postgres` a la base exacta `sagab`:
--   psql ... --set=migrator_password='...' --file=provision-roles.sql
-- El secreto no se almacena en este repositorio. PostgreSQL lo persiste como
-- SCRAM-SHA-256 porque password_encryption se fija dentro de la transaccion.
\if :{?migrator_password}
\else
  \echo 'ERROR: falta --set=migrator_password=...'
  \quit 64
\endif

BEGIN;
SELECT pg_advisory_xact_lock(hashtextextended('sagab:provision:roles', 0));

CREATE TEMP TABLE provision_roles_input ON COMMIT DROP AS
SELECT :'migrator_password'::TEXT AS migrator_password;

DO $preflight$
DECLARE
    v_password TEXT;
    v_super BOOLEAN;
BEGIN
    IF current_database() <> 'sagab' THEN
        RAISE EXCEPTION 'Provisionamiento rechazado: la base debe llamarse sagab';
    END IF;

    SELECT rolsuper INTO v_super FROM pg_roles WHERE rolname = session_user;
    IF session_user <> 'postgres' OR v_super IS DISTINCT FROM true THEN
        RAISE EXCEPTION
            'Provisionamiento rechazado: conectese localmente como postgres';
    END IF;

    IF to_regclass('sagab.usuario') IS NULL
       OR to_regclass('auditoria.registro_cambio') IS NULL THEN
        RAISE EXCEPTION
            'Primero instale el esquema heredado SAGAB; faltan objetos base';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sagab_app')
       OR NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sagab_auditor')
       OR NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sagab_readonly') THEN
        RAISE EXCEPTION
            'Faltan roles heredados; revise la ejecucion de 04_roles_bd.sql';
    END IF;

    SELECT migrator_password INTO STRICT v_password FROM provision_roles_input;
    IF length(v_password) < 24 OR length(v_password) > 200
       OR v_password ~ '[[:space:]]'
       OR upper(v_password) LIKE '%CAMBIAR%'
       OR upper(v_password) LIKE '%PASSWORD%' THEN
        RAISE EXCEPTION
            'La clave del migrador debe tener 24-200 caracteres, sin espacios ni marcadores';
    END IF;
END
$preflight$;

DO $crear_roles$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sagab_owner') THEN
        CREATE ROLE sagab_owner NOLOGIN;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sagab_migrator') THEN
        CREATE ROLE sagab_migrator LOGIN;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sagab_backup') THEN
        CREATE ROLE sagab_backup NOLOGIN;
    END IF;
END
$crear_roles$;

ALTER ROLE sagab_owner
    NOLOGIN NOSUPERUSER INHERIT NOCREATEDB NOCREATEROLE
    NOREPLICATION NOBYPASSRLS CONNECTION LIMIT -1 PASSWORD NULL;

SET LOCAL password_encryption = 'scram-sha-256';
ALTER ROLE sagab_migrator
    LOGIN NOSUPERUSER INHERIT NOCREATEDB NOCREATEROLE
    NOREPLICATION NOBYPASSRLS CONNECTION LIMIT 3
    PASSWORD :'migrator_password' VALID UNTIL 'infinity';

GRANT sagab_owner TO sagab_migrator;
GRANT CONNECT ON DATABASE sagab TO sagab_migrator;
ALTER ROLE sagab_migrator IN DATABASE sagab
    SET search_path = sagab, public;

-- Los auxiliares son grupos. Los operadores humanos usan logins nominales y
-- heredan el grupo; no hay passwords compartidos en el repositorio.
ALTER ROLE sagab_auditor
    NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE
    NOREPLICATION NOBYPASSRLS PASSWORD NULL;
ALTER ROLE sagab_readonly
    NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE
    NOREPLICATION NOBYPASSRLS PASSWORD NULL;
ALTER ROLE sagab_backup
    NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE
    NOREPLICATION NOBYPASSRLS PASSWORD NULL;

-- Elimina el acceso directo heredado de reportería a PII, hashes, salud y
-- finanzas. Las vistas sanitizadas deberán concederse una a una en otra
-- migracion revisada; mientras tanto el grupo queda deliberadamente en cero.
REVOKE ALL ON ALL TABLES IN SCHEMA sagab FROM sagab_readonly;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA sagab FROM sagab_readonly;
REVOKE USAGE ON SCHEMA sagab FROM sagab_readonly;

DO $revocar_defaults_heredados$
DECLARE
    v_propietario NAME;
BEGIN
    FOR v_propietario IN
        SELECT DISTINCT pg_get_userbyid(d.defaclrole)::NAME
          FROM pg_default_acl d
          JOIN pg_namespace n ON n.oid = d.defaclnamespace
         CROSS JOIN LATERAL aclexplode(d.defaclacl) a
          JOIN pg_roles beneficiario ON beneficiario.oid = a.grantee
         WHERE n.nspname = 'sagab'
           AND d.defaclobjtype = 'r'
           AND beneficiario.rolname = 'sagab_readonly'
           AND a.privilege_type = 'SELECT'
    LOOP
        EXECUTE format(
            'ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA sagab '
            'REVOKE SELECT ON TABLES FROM sagab_readonly',
            v_propietario
        );
    END LOOP;
END
$revocar_defaults_heredados$;

-- Transfiere solo objetos de los dos esquemas dedicados. Se excluye la tabla
-- de Flyway para que, en una rotacion posterior, siga siendo del migrador.
DO $transferir_propiedad$
DECLARE
    v_objeto RECORD;
BEGIN
    FOR v_objeto IN
        SELECT n.nspname, c.relname, c.relkind
          FROM pg_class c
          JOIN pg_namespace n ON n.oid = c.relnamespace
         WHERE n.nspname IN ('sagab', 'auditoria')
           AND c.relkind IN ('r', 'p', 'S', 'v', 'm', 'f')
           AND NOT (n.nspname = 'sagab' AND c.relname = 'flyway_schema_history')
         ORDER BY CASE c.relkind WHEN 'p' THEN 0 WHEN 'r' THEN 1 ELSE 2 END,
                  n.nspname, c.relname
    LOOP
        EXECUTE format(
            'ALTER %s %I.%I OWNER TO sagab_owner',
            CASE v_objeto.relkind
                WHEN 'S' THEN 'SEQUENCE'
                WHEN 'v' THEN 'VIEW'
                WHEN 'm' THEN 'MATERIALIZED VIEW'
                WHEN 'f' THEN 'FOREIGN TABLE'
                ELSE 'TABLE'
            END,
            v_objeto.nspname,
            v_objeto.relname
        );
    END LOOP;

    FOR v_objeto IN
        SELECT n.nspname, p.proname,
               pg_get_function_identity_arguments(p.oid) AS argumentos
          FROM pg_proc p
          JOIN pg_namespace n ON n.oid = p.pronamespace
         WHERE n.nspname IN ('sagab', 'auditoria')
           AND p.prokind = 'f'
    LOOP
        EXECUTE format(
            'ALTER FUNCTION %I.%I(%s) OWNER TO sagab_owner',
            v_objeto.nspname, v_objeto.proname, v_objeto.argumentos
        );
    END LOOP;

    FOR v_objeto IN
        SELECT n.nspname, t.typname
          FROM pg_type t
          JOIN pg_namespace n ON n.oid = t.typnamespace
         WHERE n.nspname IN ('sagab', 'auditoria')
           AND t.typtype IN ('d', 'e')
    LOOP
        EXECUTE format(
            'ALTER TYPE %I.%I OWNER TO sagab_owner',
            v_objeto.nspname, v_objeto.typname
        );
    END LOOP;
END
$transferir_propiedad$;

ALTER SCHEMA sagab OWNER TO sagab_owner;
ALTER SCHEMA auditoria OWNER TO sagab_owner;

GRANT CONNECT ON DATABASE sagab TO sagab_backup;
GRANT USAGE ON SCHEMA sagab, auditoria TO sagab_backup;
GRANT SELECT ON ALL TABLES IN SCHEMA sagab, auditoria TO sagab_backup;
GRANT SELECT ON ALL SEQUENCES IN SCHEMA sagab, auditoria TO sagab_backup;

ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA sagab
    REVOKE SELECT ON TABLES FROM sagab_readonly;
ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA sagab
    GRANT SELECT ON TABLES TO sagab_backup;
ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA sagab
    GRANT SELECT ON SEQUENCES TO sagab_backup;
ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA auditoria
    GRANT SELECT ON TABLES TO sagab_backup;
ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA auditoria
    GRANT SELECT ON SEQUENCES TO sagab_backup;
-- Flyway crea su historial como el login migrador, no bajo SET LOCAL ROLE.
ALTER DEFAULT PRIVILEGES FOR ROLE sagab_migrator IN SCHEMA sagab
    GRANT SELECT ON TABLES TO sagab_backup;
ALTER DEFAULT PRIVILEGES FOR ROLE sagab_migrator IN SCHEMA sagab
    GRANT SELECT ON SEQUENCES TO sagab_backup;

COMMENT ON ROLE sagab_owner IS
    'Propietario tecnico NOLOGIN de SAGAB; las migraciones ejecutan SET LOCAL ROLE.';
COMMENT ON ROLE sagab_migrator IS
    'Login minimo de Flyway; rotar y revocar LOGIN fuera de ventanas de cambio.';
COMMENT ON ROLE sagab_readonly IS
    'Grupo NOLOGIN sin acceso directo; conceder solo vistas sanitizadas revisadas.';
COMMENT ON ROLE sagab_backup IS
    'Grupo NOLOGIN de solo lectura integral para backups logicos controlados.';

COMMIT;

SELECT 'Roles provisionados; ejecute preflight, baseline y migrate como sagab_migrator' AS resultado;
