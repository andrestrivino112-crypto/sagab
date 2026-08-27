-- SAGAB — Datos familiares de matrícula sin crear cuentas de acceso.
-- Migración aditiva e idempotente: conserva representantes y usuarios históricos.
\set ON_ERROR_STOP on

BEGIN;
SELECT pg_advisory_xact_lock(hashtextextended('sagab:migration:35', 0));
SET LOCAL search_path TO pg_catalog, sagab, auditoria;

DO $preflight$
BEGIN
    IF to_regclass('sagab.estudiante') IS NULL
       OR to_regclass('sagab.representante') IS NULL
       OR to_regclass('sagab.usuario') IS NULL
       OR to_regclass('auditoria.registro_cambio') IS NULL
       OR to_regprocedure('auditoria.fn_auditar()') IS NULL THEN
        RAISE EXCEPTION
            'No se puede aplicar la migración 35: faltan componentes del esquema base.';
    END IF;
END
$preflight$;

ALTER TABLE sagab.estudiante
  ADD COLUMN IF NOT EXISTS representante_nombres VARCHAR(80),
  ADD COLUMN IF NOT EXISTS representante_apellidos VARCHAR(80),
  ADD COLUMN IF NOT EXISTS representante_cedula VARCHAR(10),
  ADD COLUMN IF NOT EXISTS parentesco VARCHAR(30),
  ADD COLUMN IF NOT EXISTS representante_email VARCHAR(120),
  ADD COLUMN IF NOT EXISTS representante_telefono VARCHAR(15),
  ADD COLUMN IF NOT EXISTS direccion VARCHAR(150);

-- Se reemplaza la función antes del backfill para que la cédula familiar tampoco llegue
-- al JSON de auditoría al copiar las matrículas históricas.
CREATE OR REPLACE FUNCTION auditoria.fn_auditar()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, auditoria, sagab
AS $auditoria$
DECLARE
    v_antes       JSONB;
    v_despues     JSONB;
    v_cols        TEXT[];
    v_pk          TEXT;
    v_usuario_app TEXT := current_setting('sagab.usuario_app', true);
    v_ip          TEXT := current_setting('sagab.ip_cliente', true);
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_despues := to_jsonb(NEW);
        v_pk := COALESCE(v_despues->>TG_ARGV[0], '?');
    ELSIF TG_OP = 'UPDATE' THEN
        v_antes := to_jsonb(OLD);
        v_despues := to_jsonb(NEW);
        v_pk := COALESCE(v_despues->>TG_ARGV[0], '?');

        SELECT array_agg(key)
        INTO v_cols
        FROM jsonb_each(v_antes) a
        WHERE a.value IS DISTINCT FROM (v_despues->a.key);

        IF v_cols IS NULL THEN
            RETURN NEW;
        END IF;
    ELSE
        v_antes := to_jsonb(OLD);
        v_pk := COALESCE(v_antes->>TG_ARGV[0], '?');
    END IF;

    v_antes := v_antes - 'hash_password' - 'cedula' - 'representante_cedula';
    v_despues := v_despues - 'hash_password' - 'cedula' - 'representante_cedula';

    INSERT INTO auditoria.registro_cambio
        (esquema, tabla, id_fila, operacion, datos_antes, datos_despues,
         columnas_modificadas, usuario_app, ip_cliente)
    VALUES
        (TG_TABLE_SCHEMA, TG_TABLE_NAME, v_pk,
         TG_OP::auditoria.tipo_operacion, v_antes, v_despues, v_cols,
         NULLIF(v_usuario_app, ''), NULLIF(v_ip, '')::INET);

    RETURN COALESCE(NEW, OLD);
END
$auditoria$;

-- Conserva en la ficha del estudiante los datos familiares de matrículas históricas.
UPDATE sagab.estudiante e
SET representante_nombres = COALESCE(e.representante_nombres, u.nombres),
    representante_apellidos = COALESCE(e.representante_apellidos, u.apellidos),
    representante_cedula = COALESCE(e.representante_cedula, u.cedula),
    parentesco = COALESCE(e.parentesco, r.parentesco),
    representante_email = COALESCE(e.representante_email, u.email),
    representante_telefono = COALESCE(e.representante_telefono, u.telefono),
    direccion = COALESCE(e.direccion, r.direccion)
FROM sagab.representante r
JOIN sagab.usuario u ON u.id_usuario = r.id_usuario
WHERE e.id_representante = r.id_representante;

COMMENT ON COLUMN sagab.estudiante.representante_nombres IS
  'Dato familiar declarado en matrícula; no implica una cuenta de usuario.';
COMMENT ON COLUMN sagab.estudiante.representante_apellidos IS
  'Dato familiar declarado en matrícula; no implica una cuenta de usuario.';
COMMENT ON COLUMN sagab.estudiante.representante_cedula IS
  'Identificación de contacto declarada en matrícula; dato sensible excluido de auditoría.';
COMMENT ON COLUMN sagab.estudiante.representante_email IS
  'Dato de contacto declarado en matrícula; no implica una cuenta de usuario.';

COMMIT;
