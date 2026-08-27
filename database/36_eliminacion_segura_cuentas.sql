-- ============================================================================
-- SAGAB — 36_eliminacion_segura_cuentas.sql
-- Baja lógica de cuentas sin destruir el historial académico o financiero.
-- ============================================================================
\set ON_ERROR_STOP on

BEGIN;

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:migracion:36_eliminacion_segura_cuentas', 0)
);

DO $migracion$
BEGIN
    IF to_regclass('sagab.usuario') IS NULL
       OR to_regclass('auditoria.evento_seguridad') IS NULL THEN
        RAISE EXCEPTION
            'No se puede aplicar la migración 36: faltan componentes del esquema base.';
    END IF;
END
$migracion$;

ALTER TABLE sagab.usuario
    ADD COLUMN IF NOT EXISTS eliminada_en TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_usuario_cuentas_vigentes
    ON sagab.usuario (id_usuario)
    WHERE eliminada_en IS NULL;

ALTER TYPE auditoria.tipo_operacion
    ADD VALUE IF NOT EXISTS 'CUENTA_ELIMINADA';

COMMIT;
