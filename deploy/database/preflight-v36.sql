\set ON_ERROR_STOP on

-- Preflight estrictamente de lectura previo a `flyway baseline -baselineVersion=36`.
-- No crea la tabla de historial ni intenta reparar una instalacion incompleta.
BEGIN TRANSACTION READ ONLY;

DO $preflight$
DECLARE
    v_faltantes TEXT[] := ARRAY[]::TEXT[];
BEGIN
    IF to_regclass('sagab.usuario') IS NULL THEN v_faltantes := array_append(v_faltantes, 'sagab.usuario'); END IF;
    IF to_regclass('sagab.estudiante') IS NULL THEN v_faltantes := array_append(v_faltantes, 'sagab.estudiante'); END IF;
    IF to_regclass('sagab.pago') IS NULL THEN v_faltantes := array_append(v_faltantes, 'sagab.pago'); END IF;
    IF to_regclass('sagab.solicitud_cambio_nota') IS NULL THEN v_faltantes := array_append(v_faltantes, 'sagab.solicitud_cambio_nota'); END IF;
    IF to_regclass('auditoria.registro_cambio') IS NULL THEN v_faltantes := array_append(v_faltantes, 'auditoria.registro_cambio'); END IF;
    IF to_regclass('auditoria.evento_seguridad') IS NULL THEN v_faltantes := array_append(v_faltantes, 'auditoria.evento_seguridad'); END IF;
    IF to_regprocedure('auditoria.fn_auditar()') IS NULL THEN v_faltantes := array_append(v_faltantes, 'auditoria.fn_auditar()'); END IF;
    IF to_regprocedure('auditoria.fn_crear_particion_siguiente_mes()') IS NULL THEN v_faltantes := array_append(v_faltantes, 'auditoria.fn_crear_particion_siguiente_mes()'); END IF;

    IF cardinality(v_faltantes) > 0 THEN
        RAISE EXCEPTION 'La base no es SAGAB v36; faltan objetos: %', array_to_string(v_faltantes, ', ');
    END IF;

    IF to_regclass('sagab.flyway_schema_history') IS NOT NULL THEN
        RAISE EXCEPTION
            'La base ya tiene historial Flyway; use flyway validate/info, no vuelva a baselinar.';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'sagab' AND table_name = 'usuario'
          AND column_name = 'eliminada_en'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'sagab' AND table_name = 'usuario'
          AND column_name = 'auth_version'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'sagab' AND table_name = 'estudiante'
          AND column_name = 'representante_cedula'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'sagab' AND table_name = 'calificacion'
          AND column_name = 'origen'
    ) THEN
        RAISE EXCEPTION
            'La base parece una version anterior o una v36 aplicada parcialmente.';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_enum e
        JOIN pg_type t ON t.oid = e.enumtypid
        JOIN pg_namespace n ON n.oid = t.typnamespace
        WHERE n.nspname = 'auditoria'
          AND t.typname = 'tipo_operacion'
          AND e.enumlabel = 'CUENTA_ELIMINADA'
    ) OR NOT EXISTS (
        SELECT 1
        FROM pg_enum e
        JOIN pg_type t ON t.oid = e.enumtypid
        JOIN pg_namespace n ON n.oid = t.typnamespace
        WHERE n.nspname = 'sagab'
          AND t.typname = 'tipo_notificacion'
          AND e.enumlabel = 'CALENDARIO'
    ) THEN
        RAISE EXCEPTION
            'La base no contiene los valores enum finales de SAGAB v36.';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.usuario
        WHERE username IS NOT NULL
        GROUP BY lower(username)
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION
            'Preflight rechazado: usernames duplicados sin distinguir mayusculas.';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.pago
        WHERE comprobante_hash IS NOT NULL
        GROUP BY id_obligacion, comprobante_hash
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION
            'Preflight rechazado: hay comprobantes duplicados por obligacion.';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.obligacion_pago o
        JOIN (
            SELECT id_obligacion, sum(valor_pagado) AS total
            FROM sagab.pago
            WHERE estado_revision = 'APROBADO'
            GROUP BY id_obligacion
        ) p ON p.id_obligacion = o.id_obligacion
        WHERE p.total > o.valor
    ) THEN
        RAISE EXCEPTION
            'Preflight rechazado: existen obligaciones sobrepagadas.';
    END IF;
END
$preflight$;

SELECT 'SAGAB v36 verificada; lista para baseline explicito' AS resultado;
COMMIT;
