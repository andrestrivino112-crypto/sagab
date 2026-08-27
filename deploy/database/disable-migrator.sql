\set ON_ERROR_STOP on

-- Cierre de una ventana Flyway. Se ejecuta conectado localmente como postgres
-- después de migrate/validate, bootstrap y onboarding. Para la siguiente
-- ventana, provision-roles.sql rota la clave y vuelve a habilitar LOGIN.
BEGIN;
SELECT pg_advisory_xact_lock(hashtextextended('sagab:provision:roles', 0));

DO $preflight$
DECLARE
    v_super BOOLEAN;
BEGIN
    SELECT rolsuper INTO v_super FROM pg_roles WHERE rolname = session_user;
    IF current_database() <> 'sagab'
       OR session_user <> 'postgres'
       OR v_super IS DISTINCT FROM true THEN
        RAISE EXCEPTION
            'Conectese como postgres a la base sagab para cerrar el migrador';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sagab_migrator') THEN
        RAISE EXCEPTION 'sagab_migrator no existe';
    END IF;
END
$preflight$;

ALTER ROLE sagab_migrator NOLOGIN PASSWORD NULL;
REVOKE CONNECT ON DATABASE sagab FROM sagab_migrator;

COMMIT;

SELECT pg_terminate_backend(pid)
  FROM pg_stat_activity
 WHERE datname = 'sagab'
   AND usename = 'sagab_migrator'
   AND pid <> pg_backend_pid();

SELECT 'sagab_migrator deshabilitado; conserve evidencia de la ventana' AS resultado;
