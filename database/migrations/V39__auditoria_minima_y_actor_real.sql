-- SAGAB V39 - minimizacion de PII en auditoria y actor de BD correcto.

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:migracion:39_auditoria_minima_y_actor_real', 0)
);

DO $rol_migracion$
BEGIN
    IF session_user <> 'sagab_migrator'
       OR NOT pg_has_role(session_user, 'sagab_owner', 'MEMBER') THEN
        RAISE EXCEPTION
            'V39 debe ejecutarse como sagab_migrator provisionado';
    END IF;
END
$rol_migracion$;

SET LOCAL ROLE sagab_owner;

DO $preflight$
BEGIN
    IF to_regclass('auditoria.registro_cambio') IS NULL
       OR to_regclass('auditoria.evento_seguridad') IS NULL
       OR to_regclass('sagab.token_credencial') IS NULL
       OR to_regprocedure('auditoria.fn_auditar()') IS NULL THEN
        RAISE EXCEPTION
            'No se puede aplicar V39: faltan la auditoria base o V37.';
    END IF;
END
$preflight$;

-- La bitacora usa una allowlist cerrada por tabla. Agregar una columna al
-- negocio nunca la incorpora implicitamente a auditoria: primero debe pasar
-- una revision de privacidad. Para tablas desconocidas se conserva solo {}.
CREATE OR REPLACE FUNCTION auditoria.fn_minimizar_json(
    p_tabla TEXT,
    p_datos JSONB
)
RETURNS JSONB
LANGUAGE plpgsql
IMMUTABLE
PARALLEL SAFE
RETURNS NULL ON NULL INPUT
SET search_path = pg_catalog
AS $funcion$
DECLARE
    v_permitidas TEXT[];
    v_resultado JSONB;
BEGIN
    v_permitidas := CASE p_tabla
        WHEN 'usuario' THEN ARRAY[
            'id_usuario', 'estado', 'intentos_fallidos', 'bloqueado_hasta',
            'ultimo_acceso', 'debe_cambiar_clave', 'creado_en',
            'actualizado_en', 'auth_version', 'eliminada_en'
        ]
        WHEN 'usuario_rol' THEN ARRAY[
            'id_usuario', 'id_rol', 'asignado_en', 'asignado_por'
        ]
        WHEN 'estudiante' THEN ARRAY[
            'id_estudiante', 'id_paralelo', 'id_representante', 'id_usuario',
            'activo', 'creado_en', 'actualizado_en'
        ]
        WHEN 'calificacion' THEN ARRAY[
            'id_calificacion', 'id_estudiante', 'id_asignacion', 'parcial',
            'nota_tarea', 'nota_clase', 'nota_examen', 'promedio',
            'registrado_por', 'creado_en', 'actualizado_en', 'origen'
        ]
        WHEN 'asistencia' THEN ARRAY[
            'id_asistencia', 'id_estudiante', 'id_paralelo', 'fecha', 'estado',
            'registrado_por', 'creado_en', 'actualizado_en'
        ]
        WHEN 'incidencia_disciplinaria' THEN ARRAY[
            'id_incidencia', 'id_estudiante', 'gravedad', 'estado',
            'fecha_incidente', 'firmada_por_representante', 'registrado_por',
            'creado_en', 'actualizado_en'
        ]
        WHEN 'obligacion_pago' THEN ARRAY[
            'id_obligacion', 'id_estudiante', 'id_rubro', 'mes',
            'valor', 'fecha_vencimiento', 'estado'
        ]
        WHEN 'pago' THEN ARRAY[
            'id_pago', 'id_obligacion', 'valor_pagado', 'metodo', 'registrado_por',
            'fecha_pago', 'estado_revision', 'revisado_por', 'fecha_revision'
        ]
        WHEN 'asignacion_docente' THEN ARRAY[
            'id_asignacion', 'id_docente', 'id_materia', 'id_paralelo', 'id_periodo'
        ]
        WHEN 'mensaje' THEN ARRAY[
            'id_mensaje', 'id_remitente', 'es_circular', 'enviado_en'
        ]
        WHEN 'rubro' THEN ARRAY[
            'id_rubro', 'tipo', 'nombre', 'valor', 'anio_lectivo'
        ]
        WHEN 'docente' THEN ARRAY[
            'id_docente', 'id_usuario', 'fecha_ingreso'
        ]
        WHEN 'representante' THEN ARRAY[
            'id_representante', 'id_usuario'
        ]
        WHEN 'tarea' THEN ARRAY[
            'id_tarea', 'id_asignacion', 'titulo', 'fecha_limite',
            'creado_por', 'creado_en', 'parcial', 'puntaje'
        ]
        WHEN 'entrega_tarea' THEN ARRAY[
            'id_entrega', 'id_tarea', 'id_estudiante', 'estado',
            'fecha_entrega', 'revisado_por', 'fecha_revision'
        ]
        WHEN 'notificacion' THEN ARRAY[
            'id_notificacion', 'id_destinatario', 'id_calificacion',
            'leido_en', 'creado_en', 'tipo'
        ]
        WHEN 'recurso_academico' THEN ARRAY[
            'id_recurso', 'id_asignacion', 'tipo', 'creado_por',
            'creado_en', 'semana', 'fecha_limite'
        ]
        WHEN 'tarea_adjunto' THEN ARRAY[
            'id_adjunto', 'id_tarea', 'creado_por', 'creado_en'
        ]
        WHEN 'evento_calendario' THEN ARRAY[
            'id_evento', 'inicio', 'fin', 'categoria', 'color', 'estado',
            'publicar_en', 'creado_por', 'creado_en', 'actualizado_en'
        ]
        WHEN 'evento_calendario_adjunto' THEN ARRAY[
            'id_adjunto', 'id_evento', 'creado_por', 'creado_en'
        ]
        WHEN 'seguimiento_dece' THEN ARRAY[
            'id_seguimiento', 'id_estudiante', 'registrado_por',
            'fecha_inicio', 'estado', 'eliminado', 'creado_en', 'actualizado_en'
        ]
        WHEN 'seguimiento_dece_historial' THEN ARRAY[
            'id_historial', 'id_seguimiento', 'estado_anterior', 'estado_nuevo',
            'cambiado_por', 'cambiado_en'
        ]
        WHEN 'seguimiento_dece_mensaje' THEN ARRAY[
            'id_seguimiento_mensaje', 'id_seguimiento', 'id_mensaje',
            'id_destinatario', 'enviado_por', 'creado_en'
        ]
        WHEN 'solicitud_cambio_nota' THEN ARRAY[
            'id_solicitud', 'id_entrega', 'estado', 'solicitado_por',
            'solicitado_en', 'resuelto_por', 'resuelto_en'
        ]
        WHEN 'token_credencial' THEN ARRAY[
            'id_token', 'id_usuario', 'tipo', 'expira_en', 'usado_en',
            'revocado_en', 'creado_por', 'envio_estado', 'intentos_envio',
            'ultimo_error_en', 'creado_en'
        ]
        ELSE ARRAY[]::TEXT[]
    END;

    SELECT COALESCE(jsonb_object_agg(e.key, e.value ORDER BY e.key), '{}'::JSONB)
      INTO v_resultado
      FROM jsonb_each(p_datos) AS e
     WHERE e.key = ANY (v_permitidas);

    RETURN v_resultado;
END
$funcion$;

ALTER FUNCTION auditoria.fn_minimizar_json(TEXT, JSONB) OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION auditoria.fn_minimizar_json(TEXT, JSONB) FROM PUBLIC;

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

        SELECT array_agg(key ORDER BY key)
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

    v_antes := auditoria.fn_minimizar_json(TG_TABLE_NAME, v_antes);
    v_despues := auditoria.fn_minimizar_json(TG_TABLE_NAME, v_despues);

    INSERT INTO auditoria.registro_cambio
        (esquema, tabla, id_fila, operacion, datos_antes, datos_despues,
         columnas_modificadas, usuario_bd, usuario_app, ip_cliente)
    VALUES
        (TG_TABLE_SCHEMA, TG_TABLE_NAME, v_pk,
         TG_OP::auditoria.tipo_operacion, v_antes, v_despues, v_cols,
         session_user, NULLIF(v_usuario_app, ''), NULLIF(v_ip, '')::INET);

    RETURN COALESCE(NEW, OLD);
END
$auditoria$;

ALTER FUNCTION auditoria.fn_auditar() OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION auditoria.fn_auditar() FROM PUBLIC;

-- Los tokens se auditan solo después de instalar la funcion minimizadora, de
-- modo que su hash nunca atraviesa la bitacora ni siquiera por unos segundos.
DO $trigger_token$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_trigger
        WHERE tgrelid = 'sagab.token_credencial'::regclass
          AND tgname = 'trg_audit_token_credencial'
          AND NOT tgisinternal
    ) THEN
        CREATE TRIGGER trg_audit_token_credencial
        AFTER INSERT OR UPDATE OR DELETE ON sagab.token_credencial
        FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_token');
    END IF;
END
$trigger_token$;

-- La inmutabilidad solo admite una excepcion controlada: una funcion de
-- mantenimiento SECURITY DEFINER propiedad del dueño del esquema auditoria.
-- sagab_app puede definir el GUC, pero nunca cumple la comprobacion de dueño.
CREATE OR REPLACE FUNCTION auditoria.fn_bloquear()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, auditoria
AS $bloqueo$
DECLARE
    v_dueno NAME;
BEGIN
    SELECT pg_get_userbyid(n.nspowner)
      INTO v_dueno
      FROM pg_namespace n
     WHERE n.nspname = 'auditoria';

    IF current_setting('sagab.mantenimiento_auditoria', true) = 'permitido'
       AND current_user = v_dueno THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    RAISE EXCEPTION 'Los registros de auditoria son inmutables (tabla %)', TG_TABLE_NAME
        USING ERRCODE = '42501';
END
$bloqueo$;

ALTER FUNCTION auditoria.fn_bloquear() OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION auditoria.fn_bloquear() FROM PUBLIC;

-- La redaccion historica es deliberadamente MANUAL, acotada y reanudable. No
-- se invoca desde la migracion para evitar un lock largo sobre una base real.
CREATE OR REPLACE FUNCTION auditoria.fn_redactar_historico(
    p_antes_de TIMESTAMPTZ,
    p_limite INTEGER DEFAULT 1000
)
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, auditoria
AS $redaccion$
DECLARE
    v_actualizadas INTEGER;
    v_dueno NAME;
BEGIN
    IF p_antes_de IS NULL OR p_antes_de > now() THEN
        RAISE EXCEPTION 'p_antes_de debe ser una fecha pasada';
    END IF;
    IF p_limite NOT BETWEEN 1 AND 10000 THEN
        RAISE EXCEPTION 'p_limite debe estar entre 1 y 10000';
    END IF;

    SELECT pg_get_userbyid(n.nspowner)
      INTO v_dueno
      FROM pg_namespace n
     WHERE n.nspname = 'auditoria';
    IF current_user <> v_dueno THEN
        RAISE EXCEPTION 'La funcion debe pertenecer al dueño del esquema auditoria';
    END IF;

    PERFORM set_config('sagab.mantenimiento_auditoria', 'permitido', true);

    WITH candidatos AS (
        SELECT r.id_registro,
               r.ejecutado_en,
               auditoria.fn_minimizar_json(r.tabla, r.datos_antes) AS antes_minimo,
               auditoria.fn_minimizar_json(r.tabla, r.datos_despues) AS despues_minimo
          FROM auditoria.registro_cambio r
         WHERE r.ejecutado_en < p_antes_de
           AND (r.datos_antes IS DISTINCT FROM auditoria.fn_minimizar_json(r.tabla, r.datos_antes)
             OR r.datos_despues IS DISTINCT FROM auditoria.fn_minimizar_json(r.tabla, r.datos_despues))
         ORDER BY r.ejecutado_en, r.id_registro
         LIMIT p_limite
         FOR UPDATE SKIP LOCKED
    ), actualizados AS (
        UPDATE auditoria.registro_cambio r
           SET datos_antes = c.antes_minimo,
               datos_despues = c.despues_minimo
          FROM candidatos c
         WHERE r.id_registro = c.id_registro
           AND r.ejecutado_en = c.ejecutado_en
        RETURNING 1
    )
    SELECT count(*) INTO v_actualizadas FROM actualizados;

    RETURN v_actualizadas;
END
$redaccion$;

ALTER FUNCTION auditoria.fn_redactar_historico(TIMESTAMPTZ, INTEGER)
    OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION auditoria.fn_redactar_historico(TIMESTAMPTZ, INTEGER) FROM PUBLIC;

COMMENT ON FUNCTION auditoria.fn_redactar_historico(TIMESTAMPTZ, INTEGER) IS
    'Redacta PII historica en lotes. Solo el dueño de auditoria puede ejecutarla; nunca es automatica.';
