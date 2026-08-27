\set ON_ERROR_STOP on

-- SOLO para la aceptación Docker cuando Flyway CLI no está instalado. Nunca
-- ejecutar en una base real: no calcula checksums ni sustituye `flyway migrate`.
DO $guard$
BEGIN
    IF current_database() !~ '^sagab(_restore_[a-z0-9_]+)?$'
       OR session_user <> 'sagab_migrator'
       OR to_regclass('sagab.flyway_schema_history') IS NOT NULL THEN
        RAISE EXCEPTION 'Fixture Flyway rechazado fuera de una base efimera limpia';
    END IF;
END
$guard$;

CREATE TABLE sagab.flyway_schema_history (
    installed_rank INTEGER NOT NULL PRIMARY KEY,
    version VARCHAR(50),
    description VARCHAR(200) NOT NULL,
    type VARCHAR(20) NOT NULL,
    script VARCHAR(1000) NOT NULL,
    checksum INTEGER,
    installed_by VARCHAR(100) NOT NULL,
    installed_on TIMESTAMP NOT NULL DEFAULT now(),
    execution_time INTEGER NOT NULL,
    success BOOLEAN NOT NULL
);

CREATE INDEX flyway_schema_history_s_idx
    ON sagab.flyway_schema_history (success);

INSERT INTO sagab.flyway_schema_history
    (installed_rank, version, description, type, script, checksum,
     installed_by, installed_on, execution_time, success)
VALUES
    (1, '36', 'legacy verificado 01-36', 'BASELINE', '<< Flyway Baseline >>', NULL,
     session_user, statement_timestamp(), 0, true),
    (2, '37', 'credenciales comerciales y roles', 'SQL',
     'V37__credenciales_comerciales_y_roles.sql', NULL,
     session_user, statement_timestamp(), 0, true),
    (3, '38', 'integridad financiera concurrente', 'SQL',
     'V38__integridad_financiera_concurrente.sql', NULL,
     session_user, statement_timestamp(), 0, true),
    (4, '39', 'auditoria minima y actor real', 'SQL',
     'V39__auditoria_minima_y_actor_real.sql', NULL,
     session_user, statement_timestamp(), 0, true),
    (5, '40', 'retencion y particiones seguras', 'SQL',
     'V40__retencion_y_particiones_seguras.sql', NULL,
     session_user, statement_timestamp(), 0, true),
    (6, '41', 'compatibilidad jpa token credencial', 'SQL',
     'V41__compatibilidad_jpa_token_credencial.sql', NULL,
     session_user, statement_timestamp(), 0, true),
    (7, '42', 'super admin permanente', 'SQL',
     'V42__super_admin_permanente.sql', NULL,
     session_user, statement_timestamp(), 0, true);

COMMENT ON TABLE sagab.flyway_schema_history IS
    'Fixture de aceptación; Flyway real crea y administra esta tabla en producción.';
