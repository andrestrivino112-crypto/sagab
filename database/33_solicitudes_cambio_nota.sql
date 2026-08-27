-- ============================================================================
-- SAGAB — 33_solicitudes_cambio_nota.sql
-- Libro de notas automático por actividades y flujo formal de correcciones.
-- ============================================================================
\set ON_ERROR_STOP on

BEGIN;

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:migracion:33_solicitudes_cambio_nota', 0)
);

SET LOCAL search_path TO pg_catalog, sagab, auditoria;

DO $preflight$
BEGIN
    IF to_regclass('sagab.entrega_tarea') IS NULL
       OR to_regclass('sagab.calificacion') IS NULL
       OR to_regclass('sagab.usuario') IS NULL
       OR to_regclass('auditoria.registro_cambio') IS NULL
       OR to_regprocedure('auditoria.fn_auditar()') IS NULL THEN
        RAISE EXCEPTION 'No se puede aplicar la migración 33: faltan componentes del esquema base.';
    END IF;
END
$preflight$;

-- Distingue los registros históricos digitados de aquellos que SAGAB mantiene a
-- partir del promedio de actividades revisadas. El DEFAULT preserva datos previos.
ALTER TABLE sagab.calificacion
    ADD COLUMN IF NOT EXISTS origen VARCHAR(20) NOT NULL DEFAULT 'MANUAL';

DO $constraint_origen$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'calificacion_origen_check'
          AND conrelid = 'sagab.calificacion'::regclass
    ) THEN
        ALTER TABLE sagab.calificacion
            ADD CONSTRAINT calificacion_origen_check
            CHECK (origen IN ('MANUAL', 'ACTIVIDADES'));
    END IF;
END
$constraint_origen$;

DO $tipo$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace
        WHERE n.nspname = 'sagab' AND t.typname = 'estado_solicitud_nota'
    ) THEN
        CREATE TYPE sagab.estado_solicitud_nota AS ENUM ('PENDIENTE', 'APROBADA', 'RECHAZADA');
    END IF;
END
$tipo$;

CREATE TABLE IF NOT EXISTS sagab.solicitud_cambio_nota (
    id_solicitud       BIGSERIAL PRIMARY KEY,
    id_entrega         BIGINT NOT NULL REFERENCES sagab.entrega_tarea(id_entrega),
    nota_actual        NUMERIC(4,2) NOT NULL CHECK (nota_actual BETWEEN 1 AND 10),
    nota_solicitada    NUMERIC(4,2) NOT NULL CHECK (nota_solicitada BETWEEN 1 AND 10),
    motivo             VARCHAR(500) NOT NULL CHECK (length(trim(motivo)) >= 10),
    estado             sagab.estado_solicitud_nota NOT NULL DEFAULT 'PENDIENTE',
    solicitado_por     BIGINT NOT NULL REFERENCES sagab.usuario(id_usuario),
    solicitado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
    resuelto_por       BIGINT REFERENCES sagab.usuario(id_usuario),
    resuelto_en        TIMESTAMPTZ,
    respuesta          VARCHAR(500),
    CHECK (nota_actual <> nota_solicitada),
    CHECK (
        (estado = 'PENDIENTE' AND resuelto_por IS NULL AND resuelto_en IS NULL)
        OR
        (estado IN ('APROBADA', 'RECHAZADA') AND resuelto_por IS NOT NULL AND resuelto_en IS NOT NULL)
    )
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_solicitud_nota_pendiente_entrega
    ON sagab.solicitud_cambio_nota (id_entrega)
    WHERE estado = 'PENDIENTE';

CREATE INDEX IF NOT EXISTS idx_solicitud_nota_estado_fecha
    ON sagab.solicitud_cambio_nota (estado, solicitado_en DESC);

CREATE INDEX IF NOT EXISTS idx_solicitud_nota_docente_fecha
    ON sagab.solicitud_cambio_nota (solicitado_por, solicitado_en DESC);

DO $auditoria$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = 'trg_audit_solicitud_cambio_nota') THEN
        CREATE TRIGGER trg_audit_solicitud_cambio_nota
        AFTER INSERT OR UPDATE OR DELETE ON sagab.solicitud_cambio_nota
        FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_solicitud');
    END IF;
END
$auditoria$;

COMMIT;
