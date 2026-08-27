-- SAGAB V40 - politica de retencion desactivada por defecto y mantenimiento
-- seguro de particiones. Esta migracion NO elimina registros automaticamente.

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:migracion:40_retencion_y_particiones_seguras', 0)
);

DO $rol_migracion$
BEGIN
    IF session_user <> 'sagab_migrator'
       OR NOT pg_has_role(session_user, 'sagab_owner', 'MEMBER') THEN
        RAISE EXCEPTION
            'V40 debe ejecutarse como sagab_migrator provisionado';
    END IF;
END
$rol_migracion$;

SET LOCAL ROLE sagab_owner;

DO $preflight$
BEGIN
    IF to_regclass('auditoria.registro_cambio') IS NULL
       OR to_regclass('auditoria.registro_cambio_default') IS NULL
       OR to_regclass('auditoria.evento_seguridad') IS NULL
       OR to_regclass('sagab.token_credencial') IS NULL
       OR to_regprocedure('auditoria.fn_bloquear()') IS NULL THEN
        RAISE EXCEPTION
            'No se puede aplicar V40: faltan la auditoria base o V37-V39.';
    END IF;
END
$preflight$;

CREATE TABLE auditoria.politica_retencion (
    categoria          VARCHAR(40) PRIMARY KEY,
    dias_retencion     INTEGER,
    habilitada         BOOLEAN NOT NULL DEFAULT false,
    bloqueo_legal      BOOLEAN NOT NULL DEFAULT true,
    requiere_exportar  BOOLEAN NOT NULL DEFAULT true,
    aprobado_por       VARCHAR(120),
    aprobado_en        TIMESTAMPTZ,
    actualizado_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_politica_retencion_categoria CHECK (
        categoria IN ('REGISTRO_CAMBIO', 'EVENTO_SEGURIDAD', 'TOKEN_CREDENCIAL')
    ),
    CONSTRAINT ck_politica_retencion_dias CHECK (
        dias_retencion IS NULL OR dias_retencion >= 30
    ),
    CONSTRAINT ck_politica_retencion_aprobacion CHECK (
        NOT habilitada
        OR (dias_retencion IS NOT NULL AND aprobado_por IS NOT NULL AND aprobado_en IS NOT NULL)
    )
);

INSERT INTO auditoria.politica_retencion
    (categoria, dias_retencion, habilitada, bloqueo_legal, requiere_exportar)
VALUES
    ('REGISTRO_CAMBIO', NULL, false, true, true),
    ('EVENTO_SEGURIDAD', NULL, false, true, true),
    ('TOKEN_CREDENCIAL', NULL, false, true, false)
ON CONFLICT (categoria) DO NOTHING;

COMMENT ON TABLE auditoria.politica_retencion IS
    'Configuracion aprobada por responsable legal/LOPDP. V40 no activa ni ejecuta purgas.';

REVOKE ALL ON TABLE auditoria.politica_retencion
    FROM PUBLIC, sagab_app, sagab_readonly;
GRANT SELECT ON TABLE auditoria.politica_retencion TO sagab_auditor;
GRANT SELECT ON TABLE auditoria.politica_retencion TO sagab_owner;

-- Informe de candidatos: solo cuenta; nunca modifica ni elimina. Una politica
-- con bloqueo legal o deshabilitada siempre informa cero candidatos efectivos.
CREATE OR REPLACE FUNCTION auditoria.fn_evaluar_retencion()
RETURNS TABLE (
    categoria VARCHAR(40),
    habilitada BOOLEAN,
    bloqueo_legal BOOLEAN,
    fecha_corte TIMESTAMPTZ,
    candidatos BIGINT,
    requiere_exportar BOOLEAN
)
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = pg_catalog, auditoria, sagab
AS $funcion$
    SELECT p.categoria,
           p.habilitada,
           p.bloqueo_legal,
           CASE WHEN p.dias_retencion IS NULL
                THEN NULL
                ELSE now() - make_interval(days => p.dias_retencion)
           END AS fecha_corte,
           CASE
               WHEN NOT p.habilitada OR p.bloqueo_legal OR p.dias_retencion IS NULL THEN 0
               WHEN p.categoria = 'REGISTRO_CAMBIO' THEN (
                   SELECT count(*)
                   FROM auditoria.registro_cambio r
                   WHERE r.ejecutado_en < now() - make_interval(days => p.dias_retencion)
               )
               WHEN p.categoria = 'EVENTO_SEGURIDAD' THEN (
                   SELECT count(*)
                   FROM auditoria.evento_seguridad e
                   WHERE e.ejecutado_en < now() - make_interval(days => p.dias_retencion)
               )
               WHEN p.categoria = 'TOKEN_CREDENCIAL' THEN (
                   SELECT count(*)
                   FROM sagab.token_credencial t
                   WHERE t.creado_en < now() - make_interval(days => p.dias_retencion)
                     AND (t.usado_en IS NOT NULL OR t.revocado_en IS NOT NULL OR t.expira_en < now())
               )
               ELSE 0
           END AS candidatos,
           p.requiere_exportar
      FROM auditoria.politica_retencion p
     ORDER BY p.categoria
$funcion$;

ALTER FUNCTION auditoria.fn_evaluar_retencion() OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION auditoria.fn_evaluar_retencion() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION auditoria.fn_evaluar_retencion() TO sagab_auditor;

-- Crea/adjunta un mes de auditoria. Si ya hay filas en DEFAULT para el mes,
-- las mueve atomica y conservadoramente antes del ATTACH. El limite evita que
-- una omision prolongada provoque un lock masivo inesperado.
CREATE OR REPLACE FUNCTION auditoria.fn_preparar_particion_mes(
    p_mes DATE,
    p_max_filas_default INTEGER DEFAULT 100000
)
RETURNS TABLE (particion TEXT, filas_reubicadas BIGINT)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, auditoria
AS $funcion$
DECLARE
    v_inicio DATE := date_trunc('month', p_mes)::DATE;
    v_fin DATE;
    v_nombre TEXT;
    v_constraint TEXT;
    v_existentes BIGINT;
    v_movidas BIGINT := 0;
    v_dueno NAME;
BEGIN
    IF p_mes IS NULL OR v_inicio < DATE '2020-01-01' OR v_inicio > DATE '2100-12-01' THEN
        RAISE EXCEPTION 'Mes de particion fuera del rango operativo permitido';
    END IF;
    IF p_max_filas_default NOT BETWEEN 0 AND 1000000 THEN
        RAISE EXCEPTION 'p_max_filas_default debe estar entre 0 y 1000000';
    END IF;

    v_fin := (v_inicio + INTERVAL '1 month')::DATE;
    v_nombre := 'registro_cambio_' || to_char(v_inicio, 'YYYY_MM');
    v_constraint := 'ck_' || v_nombre || '_rango';

    PERFORM pg_advisory_xact_lock(
        hashtextextended('sagab:particion:' || v_nombre, 0)
    );

    IF to_regclass('auditoria.' || v_nombre) IS NOT NULL THEN
        RETURN QUERY SELECT v_nombre, 0::BIGINT;
        RETURN;
    END IF;

    SELECT count(*)
      INTO v_existentes
      FROM auditoria.registro_cambio_default d
     WHERE d.ejecutado_en >= v_inicio::TIMESTAMPTZ
       AND d.ejecutado_en < v_fin::TIMESTAMPTZ;

    IF v_existentes > p_max_filas_default THEN
        RAISE EXCEPTION
            'La particion % requiere reubicar % filas; supera el limite operativo %',
            v_nombre, v_existentes, p_max_filas_default;
    END IF;

    SELECT pg_get_userbyid(n.nspowner)
      INTO v_dueno
      FROM pg_namespace n
     WHERE n.nspname = 'auditoria';
    IF current_user <> v_dueno THEN
        RAISE EXCEPTION
            'La funcion de particiones debe pertenecer al dueño del esquema auditoria';
    END IF;

    PERFORM set_config('sagab.mantenimiento_auditoria', 'permitido', true);

    EXECUTE format(
        'CREATE TABLE auditoria.%I '
        '(LIKE auditoria.registro_cambio INCLUDING DEFAULTS INCLUDING CONSTRAINTS INCLUDING STORAGE)',
        v_nombre
    );
    EXECUTE format(
        'ALTER TABLE auditoria.%I ADD CONSTRAINT %I '
        'CHECK (ejecutado_en >= %L::timestamptz AND ejecutado_en < %L::timestamptz)',
        v_nombre, v_constraint, v_inicio::TEXT, v_fin::TEXT
    );

    EXECUTE format($sql$
        WITH movidas AS (
            DELETE FROM auditoria.registro_cambio_default
             WHERE ejecutado_en >= %L::TIMESTAMPTZ
               AND ejecutado_en < %L::TIMESTAMPTZ
            RETURNING id_registro, esquema, tabla, id_fila, operacion,
                      datos_antes, datos_despues, columnas_modificadas,
                      usuario_bd, usuario_app, ip_cliente, ejecutado_en
        )
        INSERT INTO auditoria.%I
            (id_registro, esquema, tabla, id_fila, operacion,
             datos_antes, datos_despues, columnas_modificadas,
             usuario_bd, usuario_app, ip_cliente, ejecutado_en)
        SELECT id_registro, esquema, tabla, id_fila, operacion,
               datos_antes, datos_despues, columnas_modificadas,
               usuario_bd, usuario_app, ip_cliente, ejecutado_en
          FROM movidas
        $sql$, v_inicio::TEXT, v_fin::TEXT, v_nombre
    );
    GET DIAGNOSTICS v_movidas = ROW_COUNT;

    EXECUTE format(
        'ALTER TABLE auditoria.registro_cambio '
        'ATTACH PARTITION auditoria.%I FOR VALUES FROM (%L) TO (%L)',
        v_nombre, v_inicio::TEXT, v_fin::TEXT
    );

    RETURN QUERY SELECT v_nombre, v_movidas;
END
$funcion$;

ALTER FUNCTION auditoria.fn_preparar_particion_mes(DATE, INTEGER)
    OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION auditoria.fn_preparar_particion_mes(DATE, INTEGER) FROM PUBLIC;

CREATE OR REPLACE FUNCTION auditoria.fn_preparar_horizonte_particiones(
    p_meses_adelante INTEGER DEFAULT 3,
    p_max_filas_default INTEGER DEFAULT 100000
)
RETURNS TABLE (particion TEXT, filas_reubicadas BIGINT)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, auditoria
AS $funcion$
DECLARE
    v_offset INTEGER;
    v_mes DATE;
BEGIN
    IF p_meses_adelante NOT BETWEEN 1 AND 12 THEN
        RAISE EXCEPTION 'p_meses_adelante debe estar entre 1 y 12';
    END IF;

    FOR v_offset IN 0..p_meses_adelante LOOP
        v_mes := (date_trunc('month', now()) + make_interval(months => v_offset))::DATE;
        RETURN QUERY
        SELECT *
          FROM auditoria.fn_preparar_particion_mes(v_mes, p_max_filas_default);
    END LOOP;
END
$funcion$;

ALTER FUNCTION auditoria.fn_preparar_horizonte_particiones(INTEGER, INTEGER)
    OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION auditoria.fn_preparar_horizonte_particiones(INTEGER, INTEGER) FROM PUBLIC;

-- Compatibilidad con el scheduler Java existente: conserva la firma y el
-- permiso minimo, pero delega en la rutina que sabe rescatar filas de DEFAULT.
CREATE OR REPLACE FUNCTION auditoria.fn_crear_particion_siguiente_mes()
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, auditoria
AS $funcion$
BEGIN
    PERFORM *
      FROM auditoria.fn_preparar_horizonte_particiones(3, 100000);
END
$funcion$;

ALTER FUNCTION auditoria.fn_crear_particion_siguiente_mes() OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION auditoria.fn_crear_particion_siguiente_mes() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION auditoria.fn_crear_particion_siguiente_mes() TO sagab_app;

COMMENT ON FUNCTION auditoria.fn_preparar_horizonte_particiones(INTEGER, INTEGER) IS
    'Prepara mes actual y horizonte. Operacion manual del dueño; no elimina auditoria.';
