-- ═══════════════════════════════════════════════════════════════════════════
-- SAGAB · bd.sql · PostgreSQL 17
-- Esquema completo (equivalente a las migraciones V36 + V37…V48) y datos de semilla.
--
-- Ejecutar sobre una base VACÍA y como superusuario:
--     createdb -U postgres sagab
--     psql -v ON_ERROR_STOP=1 -U postgres -d sagab -f bd.sql
--
-- No contiene contraseñas. Para usarlo con el backend:
--   1) Clave del rol de la aplicación:
--        ALTER ROLE sagab_app PASSWORD '<clave elegida>';
--   2) Activar el administrador de semilla (usuario seed.admin) con su propio hash BCrypt,
--      generado con:  htpasswd -niBC 12 ""      (copie lo que sigue a los dos puntos)
--        UPDATE sagab.usuario SET hash_password = '<hash>', estado = 'ACTIVO', debe_cambiar_clave = false
--         WHERE username = 'seed.admin';
--
-- La instalación habitual no necesita este archivo: `docker compose up` crea la base
-- con database/ y database/migrations/ (ver README).
-- ═══════════════════════════════════════════════════════════════════════════

-- Roles de base de datos (sin contraseñas)
DO $roles$
DECLARE r record;
BEGIN
  FOR r IN SELECT * FROM (VALUES
    ('sagab_owner', 'NOLOGIN'), ('sagab_app', 'LOGIN'), ('sagab_migrator', 'LOGIN'),
    ('sagab_auditor', 'NOLOGIN'), ('sagab_readonly', 'NOLOGIN'), ('sagab_backup', 'NOLOGIN')
  ) AS t(nombre, modo)
  LOOP
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r.nombre) THEN
      EXECUTE format('CREATE ROLE %I %s', r.nombre, r.modo);
    END IF;
  END LOOP;
END
$roles$;
GRANT sagab_owner TO sagab_migrator;
ALTER ROLE sagab_migrator SET search_path = sagab, public;

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

CREATE SCHEMA auditoria;

ALTER SCHEMA auditoria OWNER TO sagab_owner;

CREATE SCHEMA sagab;

ALTER SCHEMA sagab OWNER TO sagab_owner;

CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA sagab;

COMMENT ON EXTENSION pg_trgm IS 'text similarity measurement and index searching based on trigrams';

CREATE TYPE auditoria.tipo_operacion AS ENUM (
    'INSERT',
    'UPDATE',
    'DELETE',
    'LOGIN',
    'LOGIN_FALLIDO',
    'LOGOUT',
    'ACCESO_DENEGADO',
    'EXPORTACION',
    'RESTABLECIMIENTO_CLAVE',
    'CUENTA_DESHABILITADA',
    'CUENTA_HABILITADA',
    'CUENTA_ELIMINADA'
);

ALTER TYPE auditoria.tipo_operacion OWNER TO sagab_owner;

CREATE TYPE sagab.estado_asistencia AS ENUM (
    'PRESENTE',
    'AUSENCIA_JUSTIFICADA',
    'AUSENCIA_INJUSTIFICADA',
    'ATRASO'
);

ALTER TYPE sagab.estado_asistencia OWNER TO sagab_owner;

CREATE TYPE sagab.estado_entrega AS ENUM (
    'PENDIENTE',
    'ENTREGADO',
    'REVISADO'
);

ALTER TYPE sagab.estado_entrega OWNER TO sagab_owner;

CREATE TYPE sagab.estado_incidencia AS ENUM (
    'REGISTRADA',
    'EN_SEGUIMIENTO',
    'RESUELTA',
    'ESCALADA_DECE'
);

ALTER TYPE sagab.estado_incidencia OWNER TO sagab_owner;

CREATE TYPE sagab.estado_pago AS ENUM (
    'PENDIENTE',
    'PAGADO',
    'VENCIDO',
    'ANULADO'
);

ALTER TYPE sagab.estado_pago OWNER TO sagab_owner;

CREATE TYPE sagab.estado_revision_pago AS ENUM (
    'EN_REVISION',
    'APROBADO',
    'RECHAZADO'
);

ALTER TYPE sagab.estado_revision_pago OWNER TO sagab_owner;

CREATE TYPE sagab.estado_solicitud_nota AS ENUM (
    'PENDIENTE',
    'APROBADA',
    'RECHAZADA'
);

ALTER TYPE sagab.estado_solicitud_nota OWNER TO sagab_owner;

CREATE TYPE sagab.estado_usuario AS ENUM (
    'ACTIVO',
    'INACTIVO',
    'BLOQUEADO'
);

ALTER TYPE sagab.estado_usuario OWNER TO sagab_owner;

CREATE TYPE sagab.gravedad_falta AS ENUM (
    'LEVE',
    'GRAVE',
    'MUY_GRAVE'
);

ALTER TYPE sagab.gravedad_falta OWNER TO sagab_owner;

CREATE TYPE sagab.tipo_notificacion AS ENUM (
    'CALIFICACION',
    'PAGO',
    'MENSAJE',
    'SISTEMA',
    'CALENDARIO'
);

ALTER TYPE sagab.tipo_notificacion OWNER TO sagab_owner;

CREATE TYPE sagab.tipo_recurso_academico AS ENUM (
    'SILABO',
    'FORMATO',
    'LINK_CLASE',
    'MATERIAL'
);

ALTER TYPE sagab.tipo_recurso_academico OWNER TO sagab_owner;

CREATE TYPE sagab.tipo_rubro AS ENUM (
    'MATRICULA',
    'PENSION',
    'EXTRACURRICULAR',
    'OTRO'
);

ALTER TYPE sagab.tipo_rubro OWNER TO sagab_owner;

CREATE TYPE sagab.tipo_token_credencial AS ENUM (
    'ACTIVACION',
    'RECUPERACION'
);

ALTER TYPE sagab.tipo_token_credencial OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_auditar() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria', 'sagab'
    AS $$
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
$$;

ALTER FUNCTION auditoria.fn_auditar() OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_auditar_automatizacion() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria', 'sagab'
    AS $$
DECLARE anterior JSONB; posterior JSONB; clave TEXT;
BEGIN
  posterior:=jsonb_build_object('estado',NEW.estado,'intentos',NEW.intentos);
  IF TG_OP='UPDATE' THEN anterior:=jsonb_build_object('estado',OLD.estado,'intentos',OLD.intentos); END IF;
  IF TG_TABLE_NAME='evaluacion_job' THEN clave:=NEW.tipo||':'||NEW.id_recurso;
  ELSE clave:=to_jsonb(NEW)->>TG_ARGV[0]; END IF;
  INSERT INTO auditoria.registro_cambio(esquema,tabla,id_fila,operacion,datos_antes,datos_despues,
    usuario_bd,usuario_app,ip_cliente)
  VALUES(TG_TABLE_SCHEMA,TG_TABLE_NAME,clave,TG_OP::auditoria.tipo_operacion,anterior,posterior,
    session_user,COALESCE(NULLIF(current_setting('sagab.usuario_app',true),''),'sistema'),
    NULLIF(current_setting('sagab.ip_cliente',true),'')::inet);
  RETURN NEW;
END $$;

ALTER FUNCTION auditoria.fn_auditar_automatizacion() OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_auditar_clase_virtual() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria', 'sagab'
    AS $$
DECLARE
  v_antes JSONB;
  v_despues JSONB;
  v_columnas TEXT[];
BEGIN
  IF TG_OP<>'INSERT' THEN
    v_antes=jsonb_build_object('id_clase',OLD.id_clase,'id_asignacion',OLD.id_asignacion,
      'inicio',OLD.inicio,'fin',OLD.fin,'estado',OLD.estado,'version',OLD.version,'creado_por',OLD.creado_por);
  END IF;
  IF TG_OP<>'DELETE' THEN
    v_despues=jsonb_build_object('id_clase',NEW.id_clase,'id_asignacion',NEW.id_asignacion,
      'inicio',NEW.inicio,'fin',NEW.fin,'estado',NEW.estado,'version',NEW.version,'creado_por',NEW.creado_por);
  END IF;
  IF TG_OP='UPDATE' THEN
    SELECT array_agg(a.key ORDER BY a.key) INTO v_columnas FROM jsonb_each(to_jsonb(OLD)) a
      WHERE a.value IS DISTINCT FROM to_jsonb(NEW)->a.key;
  END IF;
  INSERT INTO auditoria.registro_cambio(esquema,tabla,id_fila,operacion,datos_antes,datos_despues,
    columnas_modificadas,usuario_bd,usuario_app,ip_cliente)
  VALUES(TG_TABLE_SCHEMA,TG_TABLE_NAME,COALESCE(NEW.id_clase,OLD.id_clase)::text,
    TG_OP::auditoria.tipo_operacion,v_antes,v_despues,v_columnas,session_user,
    NULLIF(current_setting('sagab.usuario_app',true),''),NULLIF(current_setting('sagab.ip_cliente',true),'')::inet);
  RETURN COALESCE(NEW,OLD);
END $$;

ALTER FUNCTION auditoria.fn_auditar_clase_virtual() OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_auditar_evaluacion() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria', 'sagab'
    AS $$
DECLARE a JSONB; d JSONB; cols TEXT[]; pk TEXT; permitidas TEXT[]:=ARRAY[
 'id_evaluacion','id_asignacion','id_tarea','id_entrega','id_intento','id_archivo',
 'numero','estado','parcial','apertura','cierre','duracion_minutos','intentos_maximos',
 'publicacion_resultados','resultados_publicados','iniciado_en','vence_en','entregado_en',
 'finalizado_en','revisado_por','revisado_en','revision','nota','nota_actual','nota_solicitada',
 'id_solicitud','solicitado_por','solicitado_en','resuelto_por','resuelto_en','creado_por','creado_en'];
BEGIN
 IF TG_OP<>'INSERT' THEN a:=to_jsonb(OLD); END IF;
 IF TG_OP<>'DELETE' THEN d:=to_jsonb(NEW); END IF;
 pk:=COALESCE(d->>TG_ARGV[0],a->>TG_ARGV[0]);
 IF TG_OP='UPDATE' THEN
  SELECT array_agg(x.key ORDER BY x.key) INTO cols FROM jsonb_each(a) x
   WHERE x.value IS DISTINCT FROM d->x.key AND x.key=ANY(permitidas);
  IF cols IS NULL THEN RETURN NEW; END IF;
 END IF;
 SELECT jsonb_object_agg(x.key,x.value) INTO a FROM jsonb_each(a) x WHERE x.key=ANY(permitidas);
 SELECT jsonb_object_agg(x.key,x.value) INTO d FROM jsonb_each(d) x WHERE x.key=ANY(permitidas);
 INSERT INTO auditoria.registro_cambio(esquema,tabla,id_fila,operacion,datos_antes,datos_despues,
  columnas_modificadas,usuario_bd,usuario_app,ip_cliente)
 VALUES(TG_TABLE_SCHEMA,TG_TABLE_NAME,pk,TG_OP::auditoria.tipo_operacion,a,d,cols,session_user,
  NULLIF(current_setting('sagab.usuario_app',true),''),NULLIF(current_setting('sagab.ip_cliente',true),'')::INET);
 RETURN COALESCE(NEW,OLD);
END $$;

ALTER FUNCTION auditoria.fn_auditar_evaluacion() OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_bloquear() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'auditoria'
    AS $$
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
$$;

ALTER FUNCTION auditoria.fn_bloquear() OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_crear_particion_siguiente_mes() RETURNS void
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria'
    SET "TimeZone" TO 'UTC'
    AS $$
BEGIN
    PERFORM *
      FROM auditoria.fn_preparar_horizonte_particiones(3, 100000);
END
$$;

ALTER FUNCTION auditoria.fn_crear_particion_siguiente_mes() OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_evaluar_retencion() RETURNS TABLE(categoria character varying, habilitada boolean, bloqueo_legal boolean, fecha_corte timestamp with time zone, candidatos bigint, requiere_exportar boolean)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria', 'sagab'
    AS $$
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
$$;

ALTER FUNCTION auditoria.fn_evaluar_retencion() OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_minimizar_json(p_tabla text, p_datos jsonb) RETURNS jsonb
    LANGUAGE plpgsql IMMUTABLE STRICT PARALLEL SAFE
    SET search_path TO 'pg_catalog'
    AS $$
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
$$;

ALTER FUNCTION auditoria.fn_minimizar_json(p_tabla text, p_datos jsonb) OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_preparar_horizonte_particiones(p_meses_adelante integer DEFAULT 3, p_max_filas_default integer DEFAULT 100000) RETURNS TABLE(particion text, filas_reubicadas bigint)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria'
    SET "TimeZone" TO 'UTC'
    AS $$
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
$$;

ALTER FUNCTION auditoria.fn_preparar_horizonte_particiones(p_meses_adelante integer, p_max_filas_default integer) OWNER TO sagab_owner;

COMMENT ON FUNCTION auditoria.fn_preparar_horizonte_particiones(p_meses_adelante integer, p_max_filas_default integer) IS 'Prepara mes actual y horizonte. Operacion manual del dueño; no elimina auditoria.';

CREATE FUNCTION auditoria.fn_preparar_particion_mes(p_mes date, p_max_filas_default integer DEFAULT 100000) RETURNS TABLE(particion text, filas_reubicadas bigint)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria'
    SET "TimeZone" TO 'UTC'
    AS $_$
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
$_$;

ALTER FUNCTION auditoria.fn_preparar_particion_mes(p_mes date, p_max_filas_default integer) OWNER TO sagab_owner;

CREATE FUNCTION auditoria.fn_redactar_historico(p_antes_de timestamp with time zone, p_limite integer DEFAULT 1000) RETURNS integer
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'auditoria'
    AS $$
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
$$;

ALTER FUNCTION auditoria.fn_redactar_historico(p_antes_de timestamp with time zone, p_limite integer) OWNER TO sagab_owner;

COMMENT ON FUNCTION auditoria.fn_redactar_historico(p_antes_de timestamp with time zone, p_limite integer) IS 'Redacta PII historica en lotes. Solo el dueño de auditoria puede ejecutarla; nunca es automatica.';

CREATE FUNCTION sagab.fn_auditar_finanzas() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'sagab'
    AS $$
BEGIN
    INSERT INTO sagab.fin_historial(tabla,id_registro,operacion,actor,estado_anterior,estado_nuevo)
    VALUES(TG_TABLE_NAME, (to_jsonb(NEW)->>'id')::BIGINT, TG_OP,
           coalesce(nullif(current_setting('sagab.usuario_app',true),''),'sistema'),
           CASE WHEN TG_OP = 'UPDATE' THEN to_jsonb(OLD)->>'estado' ELSE NULL END,
           to_jsonb(NEW)->>'estado');
    RETURN NEW;
END $$;

ALTER FUNCTION sagab.fn_auditar_finanzas() OWNER TO sagab_owner;

CREATE FUNCTION sagab.fn_fin_historial_inmutable() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'sagab'
    AS $$
BEGIN
    RAISE EXCEPTION 'La bitacora financiera es inmutable' USING ERRCODE = '42501';
END $$;

ALTER FUNCTION sagab.fn_fin_historial_inmutable() OWNER TO sagab_owner;

CREATE FUNCTION sagab.fn_normalizar_busqueda(valor text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    SET search_path TO 'pg_catalog'
    AS $$
    SELECT translate(
        lower(valor),
        'áàäâãåéèëêíìïîóòöôõúùüûñç',
        'aaaaaaeeeeiiiiooooouuuunc'
    )
$$;

ALTER FUNCTION sagab.fn_normalizar_busqueda(valor text) OWNER TO sagab_owner;

COMMENT ON FUNCTION sagab.fn_normalizar_busqueda(valor text) IS 'Normaliza texto para búsquedas de usuarios sin distinguir mayúsculas ni diacríticos comunes.';

CREATE FUNCTION sagab.fn_proteger_cuenta_super_admin() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'sagab'
    AS $$
DECLARE
    v_id_usuario BIGINT := OLD.id_usuario;
BEGIN
    IF EXISTS (
        SELECT 1
          FROM sagab.usuario_rol ur
          JOIN sagab.rol r ON r.id_rol = ur.id_rol
         WHERE ur.id_usuario = v_id_usuario
           AND r.codigo = 'SUPER_ADMIN'
    ) THEN
        IF TG_OP = 'DELETE'
           OR NEW.estado <> 'ACTIVO'::sagab.estado_usuario
           OR NEW.eliminada_en IS NOT NULL THEN
            RAISE EXCEPTION 'Una cuenta SUPER_ADMIN no puede desactivarse ni eliminarse'
                USING ERRCODE = '42501';
        END IF;
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END
$$;

ALTER FUNCTION sagab.fn_proteger_cuenta_super_admin() OWNER TO sagab_owner;

COMMENT ON FUNCTION sagab.fn_proteger_cuenta_super_admin() IS 'Impide bajas, inactivacion y eliminacion de cuentas SUPER_ADMIN permanentes.';

CREATE FUNCTION sagab.fn_proteger_rol_super_admin() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'sagab'
    AS $$
DECLARE
    v_codigo_anterior TEXT;
    v_codigo_nuevo TEXT;
    v_estado sagab.estado_usuario;
    v_eliminada_en TIMESTAMPTZ;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        SELECT codigo INTO v_codigo_anterior
          FROM sagab.rol
         WHERE id_rol = OLD.id_rol;

        IF v_codigo_anterior = 'SUPER_ADMIN'
           AND (TG_OP = 'DELETE'
                OR NEW.id_usuario IS DISTINCT FROM OLD.id_usuario
                OR NEW.id_rol IS DISTINCT FROM OLD.id_rol) THEN
            RAISE EXCEPTION 'El rol SUPER_ADMIN permanente no puede retirarse de una cuenta'
                USING ERRCODE = '42501';
        END IF;
    END IF;

    IF TG_OP <> 'DELETE' THEN
        SELECT codigo INTO v_codigo_nuevo
          FROM sagab.rol
         WHERE id_rol = NEW.id_rol;

        IF v_codigo_nuevo = 'SUPER_ADMIN' THEN
            SELECT estado, eliminada_en
              INTO STRICT v_estado, v_eliminada_en
              FROM sagab.usuario
             WHERE id_usuario = NEW.id_usuario;

            IF v_estado <> 'ACTIVO'::sagab.estado_usuario OR v_eliminada_en IS NOT NULL THEN
                RAISE EXCEPTION 'El rol SUPER_ADMIN solo puede asignarse a una cuenta activa'
                    USING ERRCODE = '42501';
            END IF;
        END IF;
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END
$$;

ALTER FUNCTION sagab.fn_proteger_rol_super_admin() OWNER TO sagab_owner;

COMMENT ON FUNCTION sagab.fn_proteger_rol_super_admin() IS 'Impide retirar SUPER_ADMIN y exige una cuenta activa al asignarlo.';

CREATE FUNCTION sagab.fn_touch_actualizado() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    NEW.actualizado_en := now();
    RETURN NEW;
END $$;

ALTER FUNCTION sagab.fn_touch_actualizado() OWNER TO sagab_owner;

CREATE FUNCTION sagab.fn_validar_pago_bancario() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'sagab'
    AS $$
BEGIN
    IF NEW.id_movimiento_bancario IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM sagab.fin_movimiento_bancario m
        WHERE m.id = NEW.id_movimiento_bancario AND m.estado IN ('VALIDADO','CONCILIADO')
          AND m.valor = NEW.valor_pagado AND m.moneda = 'USD'
          AND NEW.metodo = 'TRANSFERENCIA' AND NEW.estado_revision = 'APROBADO'
    ) THEN
        RAISE EXCEPTION 'Movimiento bancario no validado o incompatible' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END $$;

ALTER FUNCTION sagab.fn_validar_pago_bancario() OWNER TO sagab_owner;

CREATE FUNCTION sagab.fn_validar_suma_pagos() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'sagab'
    AS $$
DECLARE
    v_valor_obligacion NUMERIC(8,2);
    v_total_aprobado   NUMERIC(12,2);
BEGIN
    IF NEW.estado_revision = 'APROBADO' THEN
        SELECT o.valor
          INTO STRICT v_valor_obligacion
          FROM sagab.obligacion_pago o
         WHERE o.id_obligacion = NEW.id_obligacion
         FOR UPDATE;

        SELECT COALESCE(sum(p.valor_pagado), 0)
          INTO v_total_aprobado
          FROM sagab.pago p
         WHERE p.id_obligacion = NEW.id_obligacion
           AND p.estado_revision = 'APROBADO'
           AND p.id_pago <> COALESCE(NEW.id_pago, -1);

        v_total_aprobado := v_total_aprobado + NEW.valor_pagado;

        IF v_total_aprobado > v_valor_obligacion THEN
            RAISE EXCEPTION
                'La suma de pagos aprobados superaria el valor de la obligacion'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_pago_total_no_supera_obligacion';
        END IF;
    END IF;

    RETURN NEW;
END
$$;

ALTER FUNCTION sagab.fn_validar_suma_pagos() OWNER TO sagab_owner;

COMMENT ON FUNCTION sagab.fn_validar_suma_pagos() IS 'Serializa por obligacion y evita sobrepago aun con aprobaciones concurrentes.';

SET default_tablespace = '';

SET default_table_access_method = heap;

CREATE TABLE auditoria.evento_seguridad (
    id_evento bigint NOT NULL,
    operacion auditoria.tipo_operacion NOT NULL,
    usuario_app character varying(120),
    detalle text,
    ip_cliente inet,
    user_agent character varying(300),
    ejecutado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE auditoria.evento_seguridad OWNER TO sagab_owner;

CREATE SEQUENCE auditoria.evento_seguridad_id_evento_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

ALTER SEQUENCE auditoria.evento_seguridad_id_evento_seq OWNER TO sagab_owner;

ALTER SEQUENCE auditoria.evento_seguridad_id_evento_seq OWNED BY auditoria.evento_seguridad.id_evento;

CREATE TABLE auditoria.politica_retencion (
    categoria character varying(40) NOT NULL,
    dias_retencion integer,
    habilitada boolean DEFAULT false NOT NULL,
    bloqueo_legal boolean DEFAULT true NOT NULL,
    requiere_exportar boolean DEFAULT true NOT NULL,
    aprobado_por character varying(120),
    aprobado_en timestamp with time zone,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_politica_retencion_aprobacion CHECK (((NOT habilitada) OR ((dias_retencion IS NOT NULL) AND (aprobado_por IS NOT NULL) AND (aprobado_en IS NOT NULL)))),
    CONSTRAINT ck_politica_retencion_categoria CHECK (((categoria)::text = ANY ((ARRAY['REGISTRO_CAMBIO'::character varying, 'EVENTO_SEGURIDAD'::character varying, 'TOKEN_CREDENCIAL'::character varying])::text[]))),
    CONSTRAINT ck_politica_retencion_dias CHECK (((dias_retencion IS NULL) OR (dias_retencion >= 30)))
);

ALTER TABLE auditoria.politica_retencion OWNER TO sagab_owner;

COMMENT ON TABLE auditoria.politica_retencion IS 'Configuracion aprobada por responsable legal/LOPDP. V40 no activa ni ejecuta purgas.';

CREATE TABLE auditoria.registro_cambio (
    id_registro bigint NOT NULL,
    esquema character varying(30) NOT NULL,
    tabla character varying(60) NOT NULL,
    id_fila text NOT NULL,
    operacion auditoria.tipo_operacion NOT NULL,
    datos_antes jsonb,
    datos_despues jsonb,
    columnas_modificadas text[],
    usuario_bd character varying(60) DEFAULT CURRENT_USER NOT NULL,
    usuario_app character varying(120),
    ip_cliente inet,
    ejecutado_en timestamp with time zone DEFAULT now() NOT NULL
)
PARTITION BY RANGE (ejecutado_en);

ALTER TABLE auditoria.registro_cambio OWNER TO sagab_owner;

COMMENT ON TABLE auditoria.registro_cambio IS 'Bitácora inmutable de cambios. usuario_app se propaga desde Spring vía SET LOCAL sagab.usuario_app.';

CREATE SEQUENCE auditoria.registro_cambio_id_registro_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

ALTER SEQUENCE auditoria.registro_cambio_id_registro_seq OWNER TO sagab_owner;

ALTER SEQUENCE auditoria.registro_cambio_id_registro_seq OWNED BY auditoria.registro_cambio.id_registro;

CREATE TABLE auditoria.registro_cambio_2026_07 (
    id_registro bigint DEFAULT nextval('auditoria.registro_cambio_id_registro_seq'::regclass) NOT NULL,
    esquema character varying(30) NOT NULL,
    tabla character varying(60) NOT NULL,
    id_fila text NOT NULL,
    operacion auditoria.tipo_operacion NOT NULL,
    datos_antes jsonb,
    datos_despues jsonb,
    columnas_modificadas text[],
    usuario_bd character varying(60) DEFAULT CURRENT_USER NOT NULL,
    usuario_app character varying(120),
    ip_cliente inet,
    ejecutado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE auditoria.registro_cambio_2026_07 OWNER TO sagab_owner;

CREATE TABLE auditoria.registro_cambio_2026_08 (
    id_registro bigint DEFAULT nextval('auditoria.registro_cambio_id_registro_seq'::regclass) NOT NULL,
    esquema character varying(30) NOT NULL,
    tabla character varying(60) NOT NULL,
    id_fila text NOT NULL,
    operacion auditoria.tipo_operacion NOT NULL,
    datos_antes jsonb,
    datos_despues jsonb,
    columnas_modificadas text[],
    usuario_bd character varying(60) DEFAULT CURRENT_USER NOT NULL,
    usuario_app character varying(120),
    ip_cliente inet,
    ejecutado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE auditoria.registro_cambio_2026_08 OWNER TO sagab_owner;

CREATE TABLE auditoria.registro_cambio_2026_09 (
    id_registro bigint DEFAULT nextval('auditoria.registro_cambio_id_registro_seq'::regclass) NOT NULL,
    esquema character varying(30) NOT NULL,
    tabla character varying(60) NOT NULL,
    id_fila text NOT NULL,
    operacion auditoria.tipo_operacion NOT NULL,
    datos_antes jsonb,
    datos_despues jsonb,
    columnas_modificadas text[],
    usuario_bd character varying(60) DEFAULT CURRENT_USER NOT NULL,
    usuario_app character varying(120),
    ip_cliente inet,
    ejecutado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE auditoria.registro_cambio_2026_09 OWNER TO sagab_owner;

CREATE TABLE auditoria.registro_cambio_2027_02 (
    id_registro bigint DEFAULT nextval('auditoria.registro_cambio_id_registro_seq'::regclass) NOT NULL,
    esquema character varying(30) NOT NULL,
    tabla character varying(60) NOT NULL,
    id_fila text NOT NULL,
    operacion auditoria.tipo_operacion NOT NULL,
    datos_antes jsonb,
    datos_despues jsonb,
    columnas_modificadas text[],
    usuario_bd character varying(60) DEFAULT CURRENT_USER NOT NULL,
    usuario_app character varying(120),
    ip_cliente inet,
    ejecutado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE auditoria.registro_cambio_2027_02 OWNER TO sagab_owner;

CREATE TABLE auditoria.registro_cambio_default (
    id_registro bigint DEFAULT nextval('auditoria.registro_cambio_id_registro_seq'::regclass) NOT NULL,
    esquema character varying(30) NOT NULL,
    tabla character varying(60) NOT NULL,
    id_fila text NOT NULL,
    operacion auditoria.tipo_operacion NOT NULL,
    datos_antes jsonb,
    datos_despues jsonb,
    columnas_modificadas text[],
    usuario_bd character varying(60) DEFAULT CURRENT_USER NOT NULL,
    usuario_app character varying(120),
    ip_cliente inet,
    ejecutado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE auditoria.registro_cambio_default OWNER TO sagab_owner;

CREATE VIEW auditoria.v_historial AS
 SELECT id_registro,
    ejecutado_en,
    usuario_app,
    operacion,
    tabla,
    id_fila,
    columnas_modificadas,
    datos_antes,
    datos_despues,
    ip_cliente
   FROM auditoria.registro_cambio rc
  ORDER BY ejecutado_en DESC;

ALTER VIEW auditoria.v_historial OWNER TO sagab_owner;

CREATE TABLE sagab.asignacion_docente (
    id_asignacion bigint NOT NULL,
    id_docente bigint NOT NULL,
    id_materia bigint NOT NULL,
    id_paralelo bigint NOT NULL,
    id_periodo bigint NOT NULL
);

ALTER TABLE sagab.asignacion_docente OWNER TO sagab_owner;

ALTER TABLE sagab.asignacion_docente ALTER COLUMN id_asignacion ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.asignacion_docente_id_asignacion_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.asistencia (
    id_asistencia bigint NOT NULL,
    id_estudiante bigint NOT NULL,
    id_paralelo bigint NOT NULL,
    fecha date DEFAULT CURRENT_DATE NOT NULL,
    estado sagab.estado_asistencia DEFAULT 'PRESENTE'::sagab.estado_asistencia NOT NULL,
    justificacion character varying(300),
    documento_url character varying(255),
    registrado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.asistencia OWNER TO sagab_owner;

ALTER TABLE sagab.asistencia ALTER COLUMN id_asistencia ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.asistencia_id_asistencia_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.calificacion (
    id_calificacion bigint NOT NULL,
    id_estudiante bigint NOT NULL,
    id_asignacion bigint NOT NULL,
    parcial smallint NOT NULL,
    nota_tarea numeric(4,2),
    nota_clase numeric(4,2),
    nota_examen numeric(4,2),
    promedio numeric(4,2) GENERATED ALWAYS AS (round((((nota_tarea * 0.20) + (nota_clase * 0.20)) + (nota_examen * 0.60)), 2)) STORED,
    observacion character varying(250),
    registrado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    origen character varying(20) DEFAULT 'MANUAL'::character varying NOT NULL,
    CONSTRAINT calificacion_nota_clase_check CHECK (((nota_clase >= (0)::numeric) AND (nota_clase <= (10)::numeric))),
    CONSTRAINT calificacion_nota_examen_check CHECK (((nota_examen >= (0)::numeric) AND (nota_examen <= (10)::numeric))),
    CONSTRAINT calificacion_nota_tarea_check CHECK (((nota_tarea >= (0)::numeric) AND (nota_tarea <= (10)::numeric))),
    CONSTRAINT calificacion_origen_check CHECK (((origen)::text = ANY ((ARRAY['MANUAL'::character varying, 'ACTIVIDADES'::character varying])::text[]))),
    CONSTRAINT calificacion_parcial_check CHECK (((parcial >= 1) AND (parcial <= 3)))
);

ALTER TABLE sagab.calificacion OWNER TO sagab_owner;

ALTER TABLE sagab.calificacion ALTER COLUMN id_calificacion ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.calificacion_id_calificacion_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.clase_virtual (
    id_clase bigint NOT NULL,
    id_asignacion bigint NOT NULL,
    titulo character varying(150) NOT NULL,
    descripcion character varying(2000),
    inicio timestamp with time zone NOT NULL,
    fin timestamp with time zone NOT NULL,
    sala character varying(80) NOT NULL,
    estado character varying(20) DEFAULT 'PROGRAMADA'::character varying NOT NULL,
    actividad_posterior character varying(2000),
    version bigint DEFAULT 0 NOT NULL,
    creado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_clase_virtual_duracion CHECK (((fin > inicio) AND (fin <= (inicio + '08:00:00'::interval)))),
    CONSTRAINT clase_virtual_estado_check CHECK (((estado)::text = ANY ((ARRAY['PROGRAMADA'::character varying, 'CANCELADA'::character varying])::text[]))),
    CONSTRAINT clase_virtual_sala_check CHECK (((sala)::text ~ '^sagab-[a-z0-9-]+$'::text)),
    CONSTRAINT clase_virtual_titulo_check CHECK ((length(TRIM(BOTH FROM titulo)) > 0)),
    CONSTRAINT clase_virtual_version_check CHECK ((version >= 0))
);

ALTER TABLE sagab.clase_virtual OWNER TO sagab_owner;

ALTER TABLE sagab.clase_virtual ALTER COLUMN id_clase ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME sagab.clase_virtual_id_clase_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.docente (
    id_docente bigint NOT NULL,
    id_usuario bigint NOT NULL,
    titulo character varying(80),
    fecha_ingreso date
);

ALTER TABLE sagab.docente OWNER TO sagab_owner;

ALTER TABLE sagab.docente ALTER COLUMN id_docente ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.docente_id_docente_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.entrega_tarea (
    id_entrega bigint NOT NULL,
    id_tarea bigint NOT NULL,
    id_estudiante bigint NOT NULL,
    estado sagab.estado_entrega DEFAULT 'PENDIENTE'::sagab.estado_entrega NOT NULL,
    archivo_url character varying(500),
    archivo_nombre_original character varying(255),
    archivo_mime_type character varying(100),
    archivo_tamano_bytes bigint,
    fecha_entrega timestamp with time zone,
    observacion_docente character varying(500),
    revisado_por bigint,
    fecha_revision timestamp with time zone,
    nota numeric(4,2),
    CONSTRAINT entrega_tarea_nota_check CHECK (((nota >= (1)::numeric) AND (nota <= (10)::numeric)))
);

ALTER TABLE sagab.entrega_tarea OWNER TO sagab_owner;

ALTER TABLE sagab.entrega_tarea ALTER COLUMN id_entrega ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.entrega_tarea_id_entrega_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.estudiante (
    id_estudiante bigint NOT NULL,
    codigo character varying(15) NOT NULL,
    cedula character varying(10),
    nombres character varying(80) NOT NULL,
    apellidos character varying(80) NOT NULL,
    fecha_nacimiento date NOT NULL,
    genero character varying(1),
    id_paralelo bigint,
    id_representante bigint,
    activo boolean DEFAULT true NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    telefono character varying(15),
    tipo_sangre character varying(5),
    condicion_medica character varying(500),
    institucion_procedencia character varying(150),
    contacto_emergencia character varying(150),
    documentos_entregados text,
    id_usuario bigint,
    representante_nombres character varying(80),
    representante_apellidos character varying(80),
    representante_cedula character varying(10),
    parentesco character varying(30),
    representante_email character varying(120),
    representante_telefono character varying(15),
    direccion character varying(150),
    origen character varying(20) DEFAULT 'SAGAB'::character varying NOT NULL,
    CONSTRAINT estudiante_genero_check CHECK (((genero)::text = ANY ((ARRAY['M'::character varying, 'F'::character varying, 'O'::character varying])::text[]))),
    CONSTRAINT estudiante_origen_check CHECK (((origen)::text = ANY ((ARRAY['SAGAB'::character varying, 'CSV'::character varying, 'SOAP_EXTERNO'::character varying])::text[])))
);

ALTER TABLE sagab.estudiante OWNER TO sagab_owner;

COMMENT ON TABLE sagab.estudiante IS 'Datos de menores de edad — protegidos por LOPDP. Acceso restringido por rol.';

COMMENT ON COLUMN sagab.estudiante.representante_nombres IS 'Dato familiar declarado en matrícula; no implica una cuenta de usuario.';

COMMENT ON COLUMN sagab.estudiante.representante_apellidos IS 'Dato familiar declarado en matrícula; no implica una cuenta de usuario.';

COMMENT ON COLUMN sagab.estudiante.representante_cedula IS 'Identificación de contacto declarada en matrícula; dato sensible excluido de auditoría.';

COMMENT ON COLUMN sagab.estudiante.representante_email IS 'Dato de contacto declarado en matrícula; no implica una cuenta de usuario.';

COMMENT ON COLUMN sagab.estudiante.origen IS 'Canal por el que entró la matrícula.';

CREATE SEQUENCE sagab.estudiante_codigo_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

ALTER SEQUENCE sagab.estudiante_codigo_seq OWNER TO sagab_owner;

ALTER TABLE sagab.estudiante ALTER COLUMN id_estudiante ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.estudiante_id_estudiante_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.evaluacion (
    id_evaluacion bigint NOT NULL,
    id_asignacion bigint NOT NULL,
    id_tarea bigint,
    titulo character varying(150) NOT NULL,
    descripcion character varying(1000),
    instrucciones character varying(4000),
    parcial smallint NOT NULL,
    apertura timestamp with time zone NOT NULL,
    cierre timestamp with time zone NOT NULL,
    duracion_minutos integer NOT NULL,
    intentos_maximos integer NOT NULL,
    mezclar_preguntas boolean DEFAULT false NOT NULL,
    mezclar_opciones boolean DEFAULT false NOT NULL,
    mostrar_correctas boolean DEFAULT false NOT NULL,
    publicacion_resultados character varying(20) NOT NULL,
    resultados_publicados boolean DEFAULT false NOT NULL,
    estado character varying(20) NOT NULL,
    preguntas jsonb NOT NULL,
    creado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    revision bigint DEFAULT 0 NOT NULL,
    CONSTRAINT evaluacion_check CHECK ((cierre > apertura)),
    CONSTRAINT evaluacion_check1 CHECK (((((estado)::text = 'BORRADOR'::text) AND (id_tarea IS NULL)) OR (((estado)::text <> 'BORRADOR'::text) AND (id_tarea IS NOT NULL)))),
    CONSTRAINT evaluacion_duracion_minutos_check CHECK (((duracion_minutos >= 1) AND (duracion_minutos <= 240))),
    CONSTRAINT evaluacion_estado_check CHECK (((estado)::text = ANY ((ARRAY['BORRADOR'::character varying, 'PUBLICADA'::character varying, 'ARCHIVADA'::character varying])::text[]))),
    CONSTRAINT evaluacion_intentos_maximos_check CHECK (((intentos_maximos >= 1) AND (intentos_maximos <= 5))),
    CONSTRAINT evaluacion_parcial_check CHECK (((parcial >= 1) AND (parcial <= 3))),
    CONSTRAINT evaluacion_preguntas_check CHECK (((jsonb_typeof(preguntas) = 'array'::text) AND (jsonb_array_length(preguntas) <= 100))),
    CONSTRAINT evaluacion_publicacion_resultados_check CHECK (((publicacion_resultados)::text = ANY ((ARRAY['INMEDIATO'::character varying, 'AL_CIERRE'::character varying, 'MANUAL'::character varying])::text[]))),
    CONSTRAINT evaluacion_titulo_check CHECK ((length(TRIM(BOTH FROM titulo)) > 0))
);

ALTER TABLE sagab.evaluacion OWNER TO sagab_owner;

CREATE TABLE sagab.evaluacion_archivo (
    id_archivo bigint NOT NULL,
    id_evaluacion bigint NOT NULL,
    id_intento bigint,
    id_pregunta character varying(64),
    clave character varying(500) NOT NULL,
    nombre character varying(255) NOT NULL,
    mime character varying(100) NOT NULL,
    bytes bigint NOT NULL,
    creado_por bigint NOT NULL,
    CONSTRAINT evaluacion_archivo_bytes_check CHECK ((bytes > 0)),
    CONSTRAINT evaluacion_archivo_check CHECK ((((id_intento IS NULL) AND (id_pregunta IS NULL)) OR ((id_intento IS NOT NULL) AND (id_pregunta IS NOT NULL))))
);

ALTER TABLE sagab.evaluacion_archivo OWNER TO sagab_owner;

ALTER TABLE sagab.evaluacion_archivo ALTER COLUMN id_archivo ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.evaluacion_archivo_id_archivo_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

ALTER TABLE sagab.evaluacion ALTER COLUMN id_evaluacion ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.evaluacion_id_evaluacion_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.evaluacion_intento (
    id_intento bigint NOT NULL,
    id_evaluacion bigint NOT NULL,
    id_entrega bigint NOT NULL,
    numero integer NOT NULL,
    solicitud uuid NOT NULL,
    estado character varying(30) NOT NULL,
    iniciado_en timestamp with time zone NOT NULL,
    vence_en timestamp with time zone NOT NULL,
    entregado_en timestamp with time zone,
    respuestas jsonb DEFAULT '{}'::jsonb NOT NULL,
    puntos jsonb DEFAULT '{}'::jsonb NOT NULL,
    pendientes jsonb DEFAULT '[]'::jsonb NOT NULL,
    revisado_por bigint,
    revisado_en timestamp with time zone,
    observacion character varying(500),
    revision bigint DEFAULT 0 NOT NULL,
    CONSTRAINT evaluacion_intento_check CHECK ((vence_en > iniciado_en)),
    CONSTRAINT evaluacion_intento_check1 CHECK (((((estado)::text = 'EN_CURSO'::text) AND (entregado_en IS NULL)) OR (((estado)::text <> 'EN_CURSO'::text) AND (entregado_en IS NOT NULL)))),
    CONSTRAINT evaluacion_intento_estado_check CHECK (((estado)::text = ANY ((ARRAY['EN_CURSO'::character varying, 'PENDIENTE_REVISION'::character varying, 'CORREGIDO'::character varying])::text[]))),
    CONSTRAINT evaluacion_intento_numero_check CHECK (((numero >= 1) AND (numero <= 5))),
    CONSTRAINT evaluacion_intento_pendientes_check CHECK ((jsonb_typeof(pendientes) = 'array'::text)),
    CONSTRAINT evaluacion_intento_puntos_check CHECK ((jsonb_typeof(puntos) = 'object'::text)),
    CONSTRAINT evaluacion_intento_respuestas_check CHECK ((jsonb_typeof(respuestas) = 'object'::text))
);

ALTER TABLE sagab.evaluacion_intento OWNER TO sagab_owner;

ALTER TABLE sagab.evaluacion_intento ALTER COLUMN id_intento ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.evaluacion_intento_id_intento_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.evaluacion_job (
    tipo character varying(16) NOT NULL,
    id_recurso bigint NOT NULL,
    estado character varying(12) NOT NULL,
    intentos smallint DEFAULT 0 NOT NULL,
    proximo_intento timestamp with time zone DEFAULT now() NOT NULL,
    ultimo_error_codigo character varying(80),
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT evaluacion_job_estado_check CHECK (((estado)::text = ANY ((ARRAY['ERROR'::character varying, 'AGOTADO'::character varying, 'RESUELTO'::character varying])::text[]))),
    CONSTRAINT evaluacion_job_intentos_check CHECK (((intentos >= 0) AND (intentos <= 5))),
    CONSTRAINT evaluacion_job_tipo_check CHECK (((tipo)::text = ANY ((ARRAY['INTENTO'::character varying, 'PARTICIPANTE'::character varying])::text[])))
);

ALTER TABLE sagab.evaluacion_job OWNER TO sagab_owner;

CREATE TABLE sagab.evaluacion_participante (
    id_entrega bigint NOT NULL,
    id_evaluacion bigint NOT NULL,
    finalizado_en timestamp with time zone
);

ALTER TABLE sagab.evaluacion_participante OWNER TO sagab_owner;

CREATE TABLE sagab.evento_calendario (
    id_evento bigint NOT NULL,
    titulo character varying(150) NOT NULL,
    descripcion character varying(2000),
    inicio timestamp with time zone NOT NULL,
    fin timestamp with time zone NOT NULL,
    lugar character varying(180),
    categoria character varying(40) NOT NULL,
    color character varying(7) DEFAULT '#2E75B6'::character varying NOT NULL,
    estado character varying(20) DEFAULT 'BORRADOR'::character varying NOT NULL,
    publicar_en timestamp with time zone,
    adjunto_nombre character varying(255),
    adjunto_url character varying(500),
    creado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_evento_adjunto CHECK ((((adjunto_nombre IS NULL) AND (adjunto_url IS NULL)) OR ((adjunto_nombre IS NOT NULL) AND (adjunto_url IS NOT NULL)))),
    CONSTRAINT ck_evento_categoria CHECK (((categoria)::text = ANY ((ARRAY['INSTITUCIONAL'::character varying, 'ACADEMICO'::character varying, 'REUNION'::character varying, 'CAPACITACION'::character varying, 'EVALUACION'::character varying, 'DEPORTIVO'::character varying, 'CULTURAL'::character varying, 'OTRO'::character varying])::text[]))),
    CONSTRAINT ck_evento_color CHECK (((color)::text ~ '^#[0-9A-Fa-f]{6}$'::text)),
    CONSTRAINT ck_evento_estado CHECK (((estado)::text = ANY ((ARRAY['BORRADOR'::character varying, 'PUBLICADO'::character varying, 'OCULTO'::character varying, 'PROGRAMADO'::character varying, 'CANCELADO'::character varying])::text[]))),
    CONSTRAINT ck_evento_rango CHECK ((fin >= inicio))
);

ALTER TABLE sagab.evento_calendario OWNER TO sagab_owner;

CREATE TABLE sagab.evento_calendario_adjunto (
    id_adjunto bigint NOT NULL,
    id_evento bigint NOT NULL,
    nombre character varying(150) NOT NULL,
    archivo_url character varying(500) NOT NULL,
    archivo_nombre_original character varying(255) NOT NULL,
    archivo_mime_type character varying(100) NOT NULL,
    archivo_tamano_bytes bigint NOT NULL,
    creado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT evento_calendario_adjunto_archivo_tamano_bytes_check CHECK ((archivo_tamano_bytes > 0))
);

ALTER TABLE sagab.evento_calendario_adjunto OWNER TO sagab_owner;

ALTER TABLE sagab.evento_calendario_adjunto ALTER COLUMN id_adjunto ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.evento_calendario_adjunto_id_adjunto_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

ALTER TABLE sagab.evento_calendario ALTER COLUMN id_evento ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.evento_calendario_id_evento_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.fin_analisis_comprobante (
    id_pago bigint NOT NULL,
    estado character varying(16) NOT NULL,
    intentos smallint DEFAULT 0 NOT NULL,
    proximo_intento timestamp with time zone DEFAULT now() NOT NULL,
    importe_sugerido numeric(8,2),
    fecha_sugerida date,
    referencia_sugerida character varying(100),
    confianza numeric(5,4),
    ultimo_error_codigo character varying(80),
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT fin_analisis_comprobante_confianza_check CHECK (((confianza >= (0)::numeric) AND (confianza <= (1)::numeric))),
    CONSTRAINT fin_analisis_comprobante_estado_check CHECK (((estado)::text = ANY ((ARRAY['NO_CONFIGURADO'::character varying, 'PENDIENTE'::character varying, 'ANALIZADO'::character varying, 'ERROR'::character varying, 'AGOTADO'::character varying])::text[]))),
    CONSTRAINT fin_analisis_comprobante_importe_sugerido_check CHECK ((importe_sugerido > (0)::numeric)),
    CONSTRAINT fin_analisis_comprobante_intentos_check CHECK (((intentos >= 0) AND (intentos <= 5)))
);

ALTER TABLE sagab.fin_analisis_comprobante OWNER TO sagab_owner;

CREATE TABLE sagab.fin_beneficio (
    id bigint NOT NULL,
    id_politica bigint NOT NULL,
    id_estudiante bigint NOT NULL,
    categoria character varying(12) NOT NULL,
    tipo character varying(12) NOT NULL,
    valor numeric(8,2) NOT NULL,
    mes_inicio date NOT NULL,
    mes_fin date NOT NULL,
    autorizado_por bigint NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT fin_beneficio_categoria_check CHECK (((categoria)::text = ANY ((ARRAY['BECA'::character varying, 'DESCUENTO'::character varying])::text[]))),
    CONSTRAINT fin_beneficio_check CHECK (((valor >= (0)::numeric) AND (((tipo)::text <> 'PORCENTAJE'::text) OR (valor <= (100)::numeric)))),
    CONSTRAINT fin_beneficio_check1 CHECK (((EXTRACT(day FROM mes_fin) = (1)::numeric) AND (mes_fin >= mes_inicio))),
    CONSTRAINT fin_beneficio_mes_inicio_check CHECK ((EXTRACT(day FROM mes_inicio) = (1)::numeric)),
    CONSTRAINT fin_beneficio_tipo_check CHECK (((tipo)::text = ANY ((ARRAY['FIJO'::character varying, 'PORCENTAJE'::character varying])::text[])))
);

ALTER TABLE sagab.fin_beneficio OWNER TO sagab_owner;

ALTER TABLE sagab.fin_beneficio ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.fin_beneficio_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.fin_evento_notificacion (
    evento character varying(120) NOT NULL,
    id_destinatario bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.fin_evento_notificacion OWNER TO sagab_owner;

CREATE TABLE sagab.fin_historial (
    id bigint NOT NULL,
    tabla character varying(60) NOT NULL,
    id_registro bigint NOT NULL,
    operacion character varying(6) NOT NULL,
    actor text NOT NULL,
    estado_anterior character varying(15),
    estado_nuevo character varying(15),
    creado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.fin_historial OWNER TO sagab_owner;

ALTER TABLE sagab.fin_historial ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.fin_historial_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.fin_importacion_bancaria (
    id bigint NOT NULL,
    alias_cuenta character varying(60) NOT NULL,
    hash_archivo character(64) NOT NULL,
    importado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.fin_importacion_bancaria OWNER TO sagab_owner;

ALTER TABLE sagab.fin_importacion_bancaria ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.fin_importacion_bancaria_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.fin_movimiento_bancario (
    id bigint NOT NULL,
    id_importacion bigint NOT NULL,
    alias_cuenta character varying(60) NOT NULL,
    identificador character varying(100) NOT NULL,
    fecha date NOT NULL,
    valor numeric(8,2) NOT NULL,
    moneda character varying(3) NOT NULL,
    referencia character varying(100) NOT NULL,
    codigo_estudiante character varying(15),
    estado character varying(15) DEFAULT 'EN_REVISION'::character varying NOT NULL,
    revisado_por bigint,
    revisado_en timestamp with time zone,
    observaciones character varying(500),
    CONSTRAINT fin_movimiento_bancario_check CHECK ((((estado)::text = 'EN_REVISION'::text) OR ((revisado_por IS NOT NULL) AND (revisado_en IS NOT NULL)))),
    CONSTRAINT fin_movimiento_bancario_estado_check CHECK (((estado)::text = ANY ((ARRAY['EN_REVISION'::character varying, 'VALIDADO'::character varying, 'RECHAZADO'::character varying, 'CONCILIADO'::character varying])::text[]))),
    CONSTRAINT fin_movimiento_bancario_moneda_check CHECK (((moneda)::text = 'USD'::text)),
    CONSTRAINT fin_movimiento_bancario_valor_check CHECK ((valor > (0)::numeric))
);

ALTER TABLE sagab.fin_movimiento_bancario OWNER TO sagab_owner;

ALTER TABLE sagab.fin_movimiento_bancario ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.fin_movimiento_bancario_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.fin_politica_pension (
    id bigint NOT NULL,
    id_periodo bigint NOT NULL,
    id_rubro bigint NOT NULL,
    valor_base numeric(8,2) NOT NULL,
    mes_inicio date NOT NULL,
    mes_fin date NOT NULL,
    dia_vencimiento integer NOT NULL,
    dias_recordatorio integer DEFAULT 3 NOT NULL,
    automatica boolean DEFAULT false NOT NULL,
    creado_por bigint NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT fin_politica_pension_check CHECK (((EXTRACT(day FROM mes_fin) = (1)::numeric) AND (mes_fin >= mes_inicio))),
    CONSTRAINT fin_politica_pension_dia_vencimiento_check CHECK (((dia_vencimiento >= 1) AND (dia_vencimiento <= 31))),
    CONSTRAINT fin_politica_pension_dias_recordatorio_check CHECK (((dias_recordatorio >= 0) AND (dias_recordatorio <= 30))),
    CONSTRAINT fin_politica_pension_mes_inicio_check CHECK ((EXTRACT(day FROM mes_inicio) = (1)::numeric)),
    CONSTRAINT fin_politica_pension_valor_base_check CHECK ((valor_base >= (0)::numeric))
);

ALTER TABLE sagab.fin_politica_pension OWNER TO sagab_owner;

ALTER TABLE sagab.fin_politica_pension ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.fin_politica_pension_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.fin_preferencia_notificacion (
    rol character varying(20) NOT NULL,
    activa boolean DEFAULT true NOT NULL,
    CONSTRAINT fin_preferencia_notificacion_rol_check CHECK (((rol)::text = ANY ((ARRAY['ESTUDIANTE'::character varying, 'REPRESENTANTE'::character varying, 'ADMIN'::character varying, 'SUPER_ADMIN'::character varying])::text[])))
);

ALTER TABLE sagab.fin_preferencia_notificacion OWNER TO sagab_owner;

CREATE TABLE sagab.fin_trabajo (
    clave character varying(100) NOT NULL,
    tipo character varying(12) NOT NULL,
    id_politica bigint,
    estado character varying(12) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    intentos smallint DEFAULT 0 NOT NULL,
    proximo_intento timestamp with time zone DEFAULT now() NOT NULL,
    ultimo_error_codigo character varying(80),
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT fin_trabajo_check CHECK (((((tipo)::text = 'PENSION'::text) AND (id_politica IS NOT NULL)) OR (((tipo)::text = 'AVISOS'::text) AND (id_politica IS NULL)))),
    CONSTRAINT fin_trabajo_estado_check CHECK (((estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'ERROR'::character varying, 'AGOTADO'::character varying, 'RESUELTO'::character varying])::text[]))),
    CONSTRAINT fin_trabajo_intentos_check CHECK (((intentos >= 0) AND (intentos <= 5))),
    CONSTRAINT fin_trabajo_tipo_check CHECK (((tipo)::text = ANY ((ARRAY['PENSION'::character varying, 'AVISOS'::character varying])::text[])))
);

ALTER TABLE sagab.fin_trabajo OWNER TO sagab_migrator;

CREATE TABLE sagab.fin_transicion_pago (
    id bigint NOT NULL,
    id_pago bigint NOT NULL,
    estado_anterior character varying(15),
    estado_nuevo character varying(15) NOT NULL,
    responsable bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT fin_transicion_pago_estado_nuevo_check CHECK (((estado_nuevo)::text = ANY ((ARRAY['EN_REVISION'::character varying, 'APROBADO'::character varying, 'RECHAZADO'::character varying])::text[])))
);

ALTER TABLE sagab.fin_transicion_pago OWNER TO sagab_owner;

ALTER TABLE sagab.fin_transicion_pago ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.fin_transicion_pago_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.flyway_schema_history (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);

ALTER TABLE sagab.flyway_schema_history OWNER TO sagab_migrator;

CREATE TABLE sagab.incidencia_disciplinaria (
    id_incidencia bigint NOT NULL,
    id_estudiante bigint NOT NULL,
    gravedad sagab.gravedad_falta NOT NULL,
    estado sagab.estado_incidencia DEFAULT 'REGISTRADA'::sagab.estado_incidencia NOT NULL,
    descripcion text NOT NULL,
    fecha_incidente date DEFAULT CURRENT_DATE NOT NULL,
    acta_url character varying(255),
    firmada_por_representante boolean DEFAULT false NOT NULL,
    registrado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.incidencia_disciplinaria OWNER TO sagab_owner;

ALTER TABLE sagab.incidencia_disciplinaria ALTER COLUMN id_incidencia ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.incidencia_disciplinaria_id_incidencia_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.ingreso_clase_virtual (
    id_ingreso bigint NOT NULL,
    id_clase bigint NOT NULL,
    id_usuario bigint NOT NULL,
    primer_ingreso timestamp with time zone DEFAULT now() NOT NULL,
    ultimo_ingreso timestamp with time zone DEFAULT now() NOT NULL,
    solicitudes bigint DEFAULT 1 NOT NULL,
    CONSTRAINT ingreso_clase_virtual_solicitudes_check CHECK ((solicitudes > 0))
);

ALTER TABLE sagab.ingreso_clase_virtual OWNER TO sagab_owner;

COMMENT ON TABLE sagab.ingreso_clase_virtual IS 'Solicitud de credencial de acceso: no acredita conexión ni asistencia efectiva.';

ALTER TABLE sagab.ingreso_clase_virtual ALTER COLUMN id_ingreso ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME sagab.ingreso_clase_virtual_id_ingreso_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.materia (
    id_materia bigint NOT NULL,
    codigo character varying(15) NOT NULL,
    nombre character varying(80) NOT NULL,
    area character varying(60)
);

ALTER TABLE sagab.materia OWNER TO sagab_owner;

ALTER TABLE sagab.materia ALTER COLUMN id_materia ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.materia_id_materia_seq
    START WITH 6
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.mensaje (
    id_mensaje bigint NOT NULL,
    id_remitente bigint NOT NULL,
    asunto character varying(150) NOT NULL,
    cuerpo text NOT NULL,
    es_circular boolean DEFAULT false NOT NULL,
    enviado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.mensaje OWNER TO sagab_owner;

CREATE TABLE sagab.mensaje_destinatario (
    id_mensaje bigint NOT NULL,
    id_destinatario bigint NOT NULL,
    leido_en timestamp with time zone
);

ALTER TABLE sagab.mensaje_destinatario OWNER TO sagab_owner;

ALTER TABLE sagab.mensaje ALTER COLUMN id_mensaje ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.mensaje_id_mensaje_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.notificacion (
    id_notificacion bigint NOT NULL,
    id_destinatario bigint NOT NULL,
    id_calificacion bigint,
    materia character varying(100),
    calificacion numeric(4,2),
    mensaje character varying(500) NOT NULL,
    leido_en timestamp with time zone,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    tipo sagab.tipo_notificacion DEFAULT 'CALIFICACION'::sagab.tipo_notificacion NOT NULL,
    CONSTRAINT notificacion_calificacion_check CHECK (((calificacion >= (0)::numeric) AND (calificacion <= (10)::numeric)))
);

ALTER TABLE sagab.notificacion OWNER TO sagab_owner;

ALTER TABLE sagab.notificacion ALTER COLUMN id_notificacion ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.notificacion_id_notificacion_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.obligacion_pago (
    id_obligacion bigint NOT NULL,
    id_estudiante bigint NOT NULL,
    id_rubro bigint NOT NULL,
    mes date NOT NULL,
    valor numeric(8,2) NOT NULL,
    fecha_vencimiento date NOT NULL,
    estado sagab.estado_pago DEFAULT 'PENDIENTE'::sagab.estado_pago NOT NULL,
    id_politica_pension bigint,
    valor_base_generado numeric(8,2),
    descuento_generado numeric(8,2),
    CONSTRAINT ck_obligacion_descuento_generado CHECK (((valor_base_generado IS NULL) OR ((valor_base_generado >= (0)::numeric) AND (descuento_generado >= (0)::numeric) AND (descuento_generado <= valor_base_generado)))),
    CONSTRAINT obligacion_pago_valor_check CHECK ((valor >= (0)::numeric))
);

ALTER TABLE sagab.obligacion_pago OWNER TO sagab_owner;

ALTER TABLE sagab.obligacion_pago ALTER COLUMN id_obligacion ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.obligacion_pago_id_obligacion_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.pago (
    id_pago bigint NOT NULL,
    id_obligacion bigint NOT NULL,
    valor_pagado numeric(8,2) NOT NULL,
    metodo character varying(30) DEFAULT 'EFECTIVO'::character varying NOT NULL,
    numero_recibo character varying(20) NOT NULL,
    recibo_url character varying(255),
    registrado_por bigint NOT NULL,
    fecha_pago timestamp with time zone DEFAULT now() NOT NULL,
    banco_origen character varying(60),
    numero_referencia character varying(50),
    comprobante_url character varying(500),
    comprobante_nombre_original character varying(255),
    comprobante_mime_type character varying(100),
    comprobante_tamano_bytes bigint,
    comprobante_hash character varying(64),
    estado_revision sagab.estado_revision_pago DEFAULT 'APROBADO'::sagab.estado_revision_pago NOT NULL,
    revisado_por bigint,
    fecha_revision timestamp with time zone,
    observaciones_admin character varying(500),
    asunto character varying(150),
    clave_idempotencia character varying(100),
    id_movimiento_bancario bigint,
    CONSTRAINT chk_pago_metodo CHECK (((metodo)::text = ANY ((ARRAY['EFECTIVO'::character varying, 'TRANSFERENCIA'::character varying, 'CHEQUE'::character varying, 'TARJETA'::character varying])::text[]))),
    CONSTRAINT chk_pago_transferencia_comprobante CHECK ((((metodo)::text <> 'TRANSFERENCIA'::text) OR (comprobante_url IS NOT NULL) OR (id_movimiento_bancario IS NOT NULL))),
    CONSTRAINT pago_valor_pagado_check CHECK ((valor_pagado > (0)::numeric))
);

ALTER TABLE sagab.pago OWNER TO sagab_owner;

ALTER TABLE sagab.pago ALTER COLUMN id_pago ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.pago_id_pago_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.paralelo (
    id_paralelo bigint NOT NULL,
    nivel character varying(30) NOT NULL,
    seccion character varying(1) NOT NULL,
    anio_lectivo character varying(9) NOT NULL,
    aforo_maximo smallint DEFAULT 35 NOT NULL,
    CONSTRAINT paralelo_aforo_maximo_check CHECK (((aforo_maximo >= 1) AND (aforo_maximo <= 45)))
);

ALTER TABLE sagab.paralelo OWNER TO sagab_owner;

ALTER TABLE sagab.paralelo ALTER COLUMN id_paralelo ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.paralelo_id_paralelo_seq
    START WITH 7
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.periodo_academico (
    id_periodo bigint NOT NULL,
    nombre character varying(60) NOT NULL,
    anio_lectivo character varying(9) NOT NULL,
    fecha_inicio date NOT NULL,
    fecha_fin date NOT NULL,
    activo boolean DEFAULT false NOT NULL,
    CONSTRAINT periodo_academico_check CHECK ((fecha_fin > fecha_inicio))
);

ALTER TABLE sagab.periodo_academico OWNER TO sagab_owner;

ALTER TABLE sagab.periodo_academico ALTER COLUMN id_periodo ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.periodo_academico_id_periodo_seq
    START WITH 2
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.permiso (
    id_permiso bigint NOT NULL,
    codigo character varying(60) NOT NULL,
    modulo character varying(40) NOT NULL,
    descripcion text
);

ALTER TABLE sagab.permiso OWNER TO sagab_owner;

ALTER TABLE sagab.permiso ALTER COLUMN id_permiso ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.permiso_id_permiso_seq
    START WITH 19
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.recordatorio_clase_virtual (
    id_recordatorio bigint NOT NULL,
    id_clase bigint NOT NULL,
    id_destinatario bigint NOT NULL,
    version_clase bigint NOT NULL,
    estado character varying(20) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    intentos smallint DEFAULT 0 NOT NULL,
    proximo_intento timestamp with time zone NOT NULL,
    enviado_en timestamp with time zone,
    ultimo_error_codigo character varying(40),
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT recordatorio_clase_virtual_estado_check CHECK (((estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'ENVIADO'::character varying, 'ERROR'::character varying, 'AGOTADO'::character varying, 'CANCELADO'::character varying])::text[]))),
    CONSTRAINT recordatorio_clase_virtual_intentos_check CHECK (((intentos >= 0) AND (intentos <= 5))),
    CONSTRAINT recordatorio_clase_virtual_version_clase_check CHECK ((version_clase >= 0))
);

ALTER TABLE sagab.recordatorio_clase_virtual OWNER TO sagab_owner;

ALTER TABLE sagab.recordatorio_clase_virtual ALTER COLUMN id_recordatorio ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME sagab.recordatorio_clase_virtual_id_recordatorio_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.recordatorio_evaluacion (
    id bigint NOT NULL,
    id_evaluacion bigint NOT NULL,
    id_destinatario bigint NOT NULL,
    tipo character varying(12) NOT NULL,
    estado character varying(12) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    intentos smallint DEFAULT 0 NOT NULL,
    proximo_intento timestamp with time zone NOT NULL,
    ultimo_error_codigo character varying(80),
    CONSTRAINT recordatorio_evaluacion_estado_check CHECK (((estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'ENVIADO'::character varying, 'ERROR'::character varying, 'AGOTADO'::character varying, 'CANCELADO'::character varying])::text[]))),
    CONSTRAINT recordatorio_evaluacion_intentos_check CHECK (((intentos >= 0) AND (intentos <= 5))),
    CONSTRAINT recordatorio_evaluacion_tipo_check CHECK (((tipo)::text = ANY ((ARRAY['APERTURA'::character varying, 'CIERRE'::character varying])::text[])))
);

ALTER TABLE sagab.recordatorio_evaluacion OWNER TO sagab_owner;

ALTER TABLE sagab.recordatorio_evaluacion ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME sagab.recordatorio_evaluacion_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.recurso_academico (
    id_recurso bigint NOT NULL,
    id_asignacion bigint NOT NULL,
    tipo sagab.tipo_recurso_academico NOT NULL,
    nombre character varying(150) NOT NULL,
    archivo_url character varying(500),
    archivo_nombre_original character varying(255),
    archivo_mime_type character varying(100),
    archivo_tamano_bytes bigint,
    url_externa character varying(500),
    creado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    semana smallint,
    descripcion character varying(500),
    fecha_limite timestamp with time zone,
    CONSTRAINT ck_recurso_academico_archivo_o_enlace CHECK ((((tipo = ANY (ARRAY['LINK_CLASE'::sagab.tipo_recurso_academico, 'MATERIAL'::sagab.tipo_recurso_academico])) AND (url_externa IS NOT NULL) AND (archivo_url IS NULL)) OR ((tipo = ANY (ARRAY['SILABO'::sagab.tipo_recurso_academico, 'FORMATO'::sagab.tipo_recurso_academico, 'MATERIAL'::sagab.tipo_recurso_academico])) AND (archivo_url IS NOT NULL) AND (url_externa IS NULL)))),
    CONSTRAINT recurso_academico_semana_check CHECK (((semana >= 1) AND (semana <= 52)))
);

ALTER TABLE sagab.recurso_academico OWNER TO sagab_owner;

ALTER TABLE sagab.recurso_academico ALTER COLUMN id_recurso ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.recurso_academico_id_recurso_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.refresh_token (
    id_token bigint NOT NULL,
    id_usuario bigint NOT NULL,
    token_hash character varying(64) NOT NULL,
    expira_en timestamp with time zone NOT NULL,
    revocado boolean DEFAULT false NOT NULL,
    ip_origen inet,
    creado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.refresh_token OWNER TO sagab_owner;

ALTER TABLE sagab.refresh_token ALTER COLUMN id_token ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.refresh_token_id_token_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.representante (
    id_representante bigint NOT NULL,
    id_usuario bigint NOT NULL,
    parentesco character varying(30) DEFAULT 'PADRE/MADRE'::character varying NOT NULL,
    direccion character varying(150)
);

ALTER TABLE sagab.representante OWNER TO sagab_owner;

ALTER TABLE sagab.representante ALTER COLUMN id_representante ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.representante_id_representante_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.rol (
    id_rol bigint NOT NULL,
    codigo character varying(30) NOT NULL,
    nombre character varying(60) NOT NULL,
    descripcion text,
    creado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.rol OWNER TO sagab_owner;

COMMENT ON TABLE sagab.rol IS 'Roles del sistema (RBAC). El rol AUDITOR tiene acceso de solo lectura al esquema auditoria.';

ALTER TABLE sagab.rol ALTER COLUMN id_rol ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.rol_id_rol_seq
    START WITH 9
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.rol_permiso (
    id_rol bigint NOT NULL,
    id_permiso bigint NOT NULL
);

ALTER TABLE sagab.rol_permiso OWNER TO sagab_owner;

CREATE TABLE sagab.rubro (
    id_rubro bigint NOT NULL,
    tipo sagab.tipo_rubro NOT NULL,
    nombre character varying(80) NOT NULL,
    valor numeric(8,2) NOT NULL,
    anio_lectivo character varying(9) NOT NULL,
    CONSTRAINT rubro_valor_check CHECK ((valor >= (0)::numeric))
);

ALTER TABLE sagab.rubro OWNER TO sagab_owner;

ALTER TABLE sagab.rubro ALTER COLUMN id_rubro ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.rubro_id_rubro_seq
    START WITH 5
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.seguimiento_dece (
    id_seguimiento bigint NOT NULL,
    id_estudiante bigint NOT NULL,
    registrado_por bigint NOT NULL,
    fecha_inicio date DEFAULT CURRENT_DATE NOT NULL,
    estado character varying(30) DEFAULT 'ACTIVO'::character varying NOT NULL,
    observacion character varying(2000),
    eliminado boolean DEFAULT false NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_seguimiento_dece_estado CHECK (((estado)::text = ANY ((ARRAY['ACTIVO'::character varying, 'EN_OBSERVACION'::character varying, 'INTERVENCION'::character varying, 'RESUELTO'::character varying, 'ARCHIVADO'::character varying])::text[])))
);

ALTER TABLE sagab.seguimiento_dece OWNER TO sagab_owner;

CREATE TABLE sagab.seguimiento_dece_historial (
    id_historial bigint NOT NULL,
    id_seguimiento bigint NOT NULL,
    estado_anterior character varying(30),
    estado_nuevo character varying(30) NOT NULL,
    observacion character varying(2000),
    cambiado_por bigint NOT NULL,
    cambiado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_seguimiento_hist_estado_anterior CHECK (((estado_anterior IS NULL) OR ((estado_anterior)::text = ANY ((ARRAY['ACTIVO'::character varying, 'EN_OBSERVACION'::character varying, 'INTERVENCION'::character varying, 'RESUELTO'::character varying, 'ARCHIVADO'::character varying])::text[])))),
    CONSTRAINT ck_seguimiento_hist_estado_nuevo CHECK (((estado_nuevo)::text = ANY ((ARRAY['ACTIVO'::character varying, 'EN_OBSERVACION'::character varying, 'INTERVENCION'::character varying, 'RESUELTO'::character varying, 'ARCHIVADO'::character varying])::text[])))
);

ALTER TABLE sagab.seguimiento_dece_historial OWNER TO sagab_owner;

ALTER TABLE sagab.seguimiento_dece_historial ALTER COLUMN id_historial ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.seguimiento_dece_historial_id_historial_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

ALTER TABLE sagab.seguimiento_dece ALTER COLUMN id_seguimiento ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.seguimiento_dece_id_seguimiento_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.seguimiento_dece_mensaje (
    id_seguimiento_mensaje bigint NOT NULL,
    id_seguimiento bigint NOT NULL,
    id_mensaje bigint NOT NULL,
    id_destinatario bigint NOT NULL,
    enviado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.seguimiento_dece_mensaje OWNER TO sagab_owner;

ALTER TABLE sagab.seguimiento_dece_mensaje ALTER COLUMN id_seguimiento_mensaje ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.seguimiento_dece_mensaje_id_seguimiento_mensaje_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.solicitud_cambio_nota (
    id_solicitud bigint NOT NULL,
    id_entrega bigint NOT NULL,
    nota_actual numeric(4,2) NOT NULL,
    nota_solicitada numeric(4,2) NOT NULL,
    motivo character varying(500) NOT NULL,
    estado sagab.estado_solicitud_nota DEFAULT 'PENDIENTE'::sagab.estado_solicitud_nota NOT NULL,
    solicitado_por bigint NOT NULL,
    solicitado_en timestamp with time zone DEFAULT now() NOT NULL,
    resuelto_por bigint,
    resuelto_en timestamp with time zone,
    respuesta character varying(500),
    CONSTRAINT solicitud_cambio_nota_check CHECK ((nota_actual <> nota_solicitada)),
    CONSTRAINT solicitud_cambio_nota_check1 CHECK ((((estado = 'PENDIENTE'::sagab.estado_solicitud_nota) AND (resuelto_por IS NULL) AND (resuelto_en IS NULL)) OR ((estado = ANY (ARRAY['APROBADA'::sagab.estado_solicitud_nota, 'RECHAZADA'::sagab.estado_solicitud_nota])) AND (resuelto_por IS NOT NULL) AND (resuelto_en IS NOT NULL)))),
    CONSTRAINT solicitud_cambio_nota_motivo_check CHECK ((length(TRIM(BOTH FROM motivo)) >= 10)),
    CONSTRAINT solicitud_cambio_nota_nota_actual_check CHECK (((nota_actual >= (1)::numeric) AND (nota_actual <= (10)::numeric))),
    CONSTRAINT solicitud_cambio_nota_nota_solicitada_check CHECK (((nota_solicitada >= (1)::numeric) AND (nota_solicitada <= (10)::numeric)))
);

ALTER TABLE sagab.solicitud_cambio_nota OWNER TO sagab_owner;

ALTER TABLE sagab.solicitud_cambio_nota ALTER COLUMN id_solicitud ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.solicitud_cambio_nota_id_solicitud_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.tarea (
    id_tarea bigint NOT NULL,
    id_asignacion bigint NOT NULL,
    titulo character varying(150) NOT NULL,
    descripcion character varying(1000),
    fecha_limite timestamp with time zone NOT NULL,
    creado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    parcial smallint NOT NULL,
    puntaje numeric(5,2) DEFAULT 10.00 NOT NULL,
    CONSTRAINT tarea_parcial_check CHECK (((parcial >= 1) AND (parcial <= 3))),
    CONSTRAINT tarea_puntaje_check CHECK ((puntaje > (0)::numeric))
);

ALTER TABLE sagab.tarea OWNER TO sagab_owner;

CREATE TABLE sagab.tarea_adjunto (
    id_adjunto bigint NOT NULL,
    id_tarea bigint NOT NULL,
    nombre character varying(150) NOT NULL,
    archivo_url character varying(500) NOT NULL,
    archivo_nombre_original character varying(255) NOT NULL,
    archivo_mime_type character varying(100) NOT NULL,
    archivo_tamano_bytes bigint NOT NULL,
    creado_por bigint NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE sagab.tarea_adjunto OWNER TO sagab_owner;

ALTER TABLE sagab.tarea_adjunto ALTER COLUMN id_adjunto ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.tarea_adjunto_id_adjunto_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

ALTER TABLE sagab.tarea ALTER COLUMN id_tarea ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.tarea_id_tarea_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.token_credencial (
    id_token bigint NOT NULL,
    id_usuario bigint NOT NULL,
    tipo sagab.tipo_token_credencial NOT NULL,
    token_hash character varying(64) NOT NULL,
    expira_en timestamp with time zone NOT NULL,
    usado_en timestamp with time zone,
    revocado_en timestamp with time zone,
    creado_por bigint,
    destino_enmascarado character varying(180),
    envio_estado character varying(20) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    intentos_envio smallint DEFAULT 0 NOT NULL,
    ultimo_error_en timestamp with time zone,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_token_credencial_cierre CHECK ((NOT ((usado_en IS NOT NULL) AND (revocado_en IS NOT NULL)))),
    CONSTRAINT ck_token_credencial_envio_estado CHECK (((envio_estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'ENVIADO'::character varying, 'FALLIDO'::character varying])::text[]))),
    CONSTRAINT ck_token_credencial_fechas CHECK ((((usado_en IS NULL) OR (usado_en >= creado_en)) AND ((revocado_en IS NULL) OR (revocado_en >= creado_en)))),
    CONSTRAINT ck_token_credencial_hash CHECK (((token_hash)::text ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT ck_token_credencial_intentos CHECK (((intentos_envio >= 0) AND (intentos_envio <= 20))),
    CONSTRAINT ck_token_credencial_vigencia CHECK ((expira_en > creado_en))
);

ALTER TABLE sagab.token_credencial OWNER TO sagab_owner;

COMMENT ON TABLE sagab.token_credencial IS 'Tokens opacos de activacion/recuperacion. Solo se persiste SHA-256 hexadecimal, nunca el token.';

COMMENT ON COLUMN sagab.token_credencial.token_hash IS 'SHA-256 hexadecimal de 64 caracteres; nunca contiene el token en claro.';

COMMENT ON COLUMN sagab.token_credencial.destino_enmascarado IS 'Destino redactado para soporte; nunca guardar el correo o telefono completo.';

ALTER TABLE sagab.token_credencial ALTER COLUMN id_token ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.token_credencial_id_token_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.usuario (
    id_usuario bigint NOT NULL,
    uuid uuid DEFAULT gen_random_uuid() NOT NULL,
    email character varying(120) NOT NULL,
    hash_password character varying(255) NOT NULL,
    nombres character varying(80) NOT NULL,
    apellidos character varying(80) NOT NULL,
    cedula character varying(10),
    telefono character varying(15),
    estado sagab.estado_usuario DEFAULT 'ACTIVO'::sagab.estado_usuario NOT NULL,
    intentos_fallidos smallint DEFAULT 0 NOT NULL,
    bloqueado_hasta timestamp with time zone,
    ultimo_acceso timestamp with time zone,
    debe_cambiar_clave boolean DEFAULT true NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    username character varying(40),
    auth_version integer DEFAULT 0 NOT NULL,
    eliminada_en timestamp with time zone,
    CONSTRAINT ck_usuario_auth_version_no_negativa CHECK ((auth_version >= 0)),
    CONSTRAINT usuario_email_check CHECK (((email)::text = lower((email)::text)))
);

ALTER TABLE sagab.usuario OWNER TO sagab_owner;

COMMENT ON COLUMN sagab.usuario.hash_password IS 'Hash BCrypt fuerza 12. Cumple RNF-03 y LOPDP.';

COMMENT ON COLUMN sagab.usuario.auth_version IS 'Versión de seguridad del usuario. Todo cambio invalidador de sesiones la incrementa.';

ALTER TABLE sagab.usuario ALTER COLUMN id_usuario ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME sagab.usuario_id_usuario_seq
    START WITH 3
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE sagab.usuario_rol (
    id_usuario bigint NOT NULL,
    id_rol bigint NOT NULL,
    asignado_en timestamp with time zone DEFAULT now() NOT NULL,
    asignado_por bigint
);

ALTER TABLE sagab.usuario_rol OWNER TO sagab_owner;

ALTER TABLE ONLY auditoria.registro_cambio ATTACH PARTITION auditoria.registro_cambio_2026_07 FOR VALUES FROM ('2026-07-01 00:00:00+00') TO ('2026-08-01 00:00:00+00');

ALTER TABLE ONLY auditoria.registro_cambio ATTACH PARTITION auditoria.registro_cambio_2026_08 FOR VALUES FROM ('2026-08-01 00:00:00+00') TO ('2026-09-01 00:00:00+00');

ALTER TABLE ONLY auditoria.registro_cambio ATTACH PARTITION auditoria.registro_cambio_2026_09 FOR VALUES FROM ('2026-09-01 00:00:00+00') TO ('2026-10-01 00:00:00+00');

ALTER TABLE ONLY auditoria.registro_cambio ATTACH PARTITION auditoria.registro_cambio_2027_02 FOR VALUES FROM ('2027-02-01 00:00:00+00') TO ('2027-03-01 00:00:00+00');

ALTER TABLE ONLY auditoria.registro_cambio ATTACH PARTITION auditoria.registro_cambio_default DEFAULT;

ALTER TABLE ONLY auditoria.evento_seguridad ALTER COLUMN id_evento SET DEFAULT nextval('auditoria.evento_seguridad_id_evento_seq'::regclass);

ALTER TABLE ONLY auditoria.registro_cambio ALTER COLUMN id_registro SET DEFAULT nextval('auditoria.registro_cambio_id_registro_seq'::regclass);

ALTER TABLE ONLY auditoria.evento_seguridad
    ADD CONSTRAINT evento_seguridad_pkey PRIMARY KEY (id_evento);

ALTER TABLE ONLY auditoria.politica_retencion
    ADD CONSTRAINT politica_retencion_pkey PRIMARY KEY (categoria);

ALTER TABLE ONLY auditoria.registro_cambio
    ADD CONSTRAINT registro_cambio_pkey PRIMARY KEY (id_registro, ejecutado_en);

ALTER TABLE ONLY auditoria.registro_cambio_2026_07
    ADD CONSTRAINT registro_cambio_2026_07_pkey PRIMARY KEY (id_registro, ejecutado_en);

ALTER TABLE ONLY auditoria.registro_cambio_2026_08
    ADD CONSTRAINT registro_cambio_2026_08_pkey PRIMARY KEY (id_registro, ejecutado_en);

ALTER TABLE ONLY auditoria.registro_cambio_2026_09
    ADD CONSTRAINT registro_cambio_2026_09_pkey PRIMARY KEY (id_registro, ejecutado_en);

ALTER TABLE ONLY auditoria.registro_cambio_2027_02
    ADD CONSTRAINT registro_cambio_2027_02_pkey PRIMARY KEY (id_registro, ejecutado_en);

ALTER TABLE ONLY auditoria.registro_cambio_default
    ADD CONSTRAINT registro_cambio_default_pkey PRIMARY KEY (id_registro, ejecutado_en);

ALTER TABLE ONLY sagab.asignacion_docente
    ADD CONSTRAINT asignacion_docente_id_materia_id_paralelo_id_periodo_key UNIQUE (id_materia, id_paralelo, id_periodo);

ALTER TABLE ONLY sagab.asignacion_docente
    ADD CONSTRAINT asignacion_docente_pkey PRIMARY KEY (id_asignacion);

ALTER TABLE ONLY sagab.asistencia
    ADD CONSTRAINT asistencia_id_estudiante_fecha_key UNIQUE (id_estudiante, fecha);

ALTER TABLE ONLY sagab.asistencia
    ADD CONSTRAINT asistencia_pkey PRIMARY KEY (id_asistencia);

ALTER TABLE ONLY sagab.calificacion
    ADD CONSTRAINT calificacion_id_estudiante_id_asignacion_parcial_key UNIQUE (id_estudiante, id_asignacion, parcial);

ALTER TABLE ONLY sagab.calificacion
    ADD CONSTRAINT calificacion_pkey PRIMARY KEY (id_calificacion);

ALTER TABLE ONLY sagab.clase_virtual
    ADD CONSTRAINT clase_virtual_pkey PRIMARY KEY (id_clase);

ALTER TABLE ONLY sagab.clase_virtual
    ADD CONSTRAINT clase_virtual_sala_key UNIQUE (sala);

ALTER TABLE ONLY sagab.docente
    ADD CONSTRAINT docente_id_usuario_key UNIQUE (id_usuario);

ALTER TABLE ONLY sagab.docente
    ADD CONSTRAINT docente_pkey PRIMARY KEY (id_docente);

ALTER TABLE ONLY sagab.entrega_tarea
    ADD CONSTRAINT entrega_tarea_id_tarea_id_estudiante_key UNIQUE (id_tarea, id_estudiante);

ALTER TABLE ONLY sagab.entrega_tarea
    ADD CONSTRAINT entrega_tarea_pkey PRIMARY KEY (id_entrega);

ALTER TABLE sagab.estudiante
    ADD CONSTRAINT estudiante_cedula_formato_check CHECK (((cedula)::text ~ '^[0-9]{10}$'::text)) NOT VALID;

ALTER TABLE ONLY sagab.estudiante
    ADD CONSTRAINT estudiante_cedula_key UNIQUE (cedula);

ALTER TABLE ONLY sagab.estudiante
    ADD CONSTRAINT estudiante_codigo_key UNIQUE (codigo);

ALTER TABLE sagab.estudiante
    ADD CONSTRAINT estudiante_fecha_nacimiento_check CHECK ((fecha_nacimiento > '1900-01-01'::date)) NOT VALID;

ALTER TABLE ONLY sagab.estudiante
    ADD CONSTRAINT estudiante_id_usuario_key UNIQUE (id_usuario);

ALTER TABLE ONLY sagab.estudiante
    ADD CONSTRAINT estudiante_pkey PRIMARY KEY (id_estudiante);

ALTER TABLE sagab.estudiante
    ADD CONSTRAINT estudiante_representante_cedula_check CHECK ((((representante_cedula)::text ~ '^[0-9]{10}$'::text) AND ((representante_cedula)::text IS DISTINCT FROM (cedula)::text))) NOT VALID;

ALTER TABLE sagab.estudiante
    ADD CONSTRAINT estudiante_representante_email_check CHECK (((representante_email)::text ~ '^[^@[:space:]]+@[^@[:space:]]+\.[^@[:space:]]+$'::text)) NOT VALID;

ALTER TABLE sagab.estudiante
    ADD CONSTRAINT estudiante_representante_telefono_check CHECK (((representante_telefono)::text ~ '^(09[0-9]{8}|0[2-7][0-9]{7})$'::text)) NOT VALID;

ALTER TABLE sagab.estudiante
    ADD CONSTRAINT estudiante_telefono_check CHECK ((((telefono)::text = ''::text) OR ((telefono)::text ~ '^(09[0-9]{8}|0[2-7][0-9]{7})$'::text))) NOT VALID;

ALTER TABLE sagab.estudiante
    ADD CONSTRAINT estudiante_tipo_sangre_check CHECK (((tipo_sangre)::text = ANY ((ARRAY[''::character varying, 'A+'::character varying, 'A-'::character varying, 'B+'::character varying, 'B-'::character varying, 'AB+'::character varying, 'AB-'::character varying, 'O+'::character varying, 'O-'::character varying])::text[]))) NOT VALID;

ALTER TABLE ONLY sagab.evaluacion_archivo
    ADD CONSTRAINT evaluacion_archivo_clave_key UNIQUE (clave);

ALTER TABLE ONLY sagab.evaluacion_archivo
    ADD CONSTRAINT evaluacion_archivo_pkey PRIMARY KEY (id_archivo);

ALTER TABLE ONLY sagab.evaluacion
    ADD CONSTRAINT evaluacion_id_tarea_key UNIQUE (id_tarea);

ALTER TABLE ONLY sagab.evaluacion_intento
    ADD CONSTRAINT evaluacion_intento_id_entrega_numero_key UNIQUE (id_entrega, numero);

ALTER TABLE ONLY sagab.evaluacion_intento
    ADD CONSTRAINT evaluacion_intento_id_entrega_solicitud_key UNIQUE (id_entrega, solicitud);

ALTER TABLE ONLY sagab.evaluacion_intento
    ADD CONSTRAINT evaluacion_intento_pkey PRIMARY KEY (id_intento);

ALTER TABLE ONLY sagab.evaluacion_job
    ADD CONSTRAINT evaluacion_job_pkey PRIMARY KEY (tipo, id_recurso);

ALTER TABLE ONLY sagab.evaluacion_participante
    ADD CONSTRAINT evaluacion_participante_pkey PRIMARY KEY (id_entrega);

ALTER TABLE ONLY sagab.evaluacion
    ADD CONSTRAINT evaluacion_pkey PRIMARY KEY (id_evaluacion);

ALTER TABLE ONLY sagab.evento_calendario_adjunto
    ADD CONSTRAINT evento_calendario_adjunto_pkey PRIMARY KEY (id_adjunto);

ALTER TABLE ONLY sagab.evento_calendario
    ADD CONSTRAINT evento_calendario_pkey PRIMARY KEY (id_evento);

ALTER TABLE ONLY sagab.fin_analisis_comprobante
    ADD CONSTRAINT fin_analisis_comprobante_pkey PRIMARY KEY (id_pago);

ALTER TABLE ONLY sagab.fin_beneficio
    ADD CONSTRAINT fin_beneficio_id_politica_id_estudiante_key UNIQUE (id_politica, id_estudiante);

ALTER TABLE ONLY sagab.fin_beneficio
    ADD CONSTRAINT fin_beneficio_pkey PRIMARY KEY (id);

ALTER TABLE ONLY sagab.fin_evento_notificacion
    ADD CONSTRAINT fin_evento_notificacion_pkey PRIMARY KEY (evento, id_destinatario);

ALTER TABLE ONLY sagab.fin_historial
    ADD CONSTRAINT fin_historial_pkey PRIMARY KEY (id);

ALTER TABLE ONLY sagab.fin_importacion_bancaria
    ADD CONSTRAINT fin_importacion_bancaria_alias_cuenta_hash_archivo_key UNIQUE (alias_cuenta, hash_archivo);

ALTER TABLE ONLY sagab.fin_importacion_bancaria
    ADD CONSTRAINT fin_importacion_bancaria_pkey PRIMARY KEY (id);

ALTER TABLE ONLY sagab.fin_movimiento_bancario
    ADD CONSTRAINT fin_movimiento_bancario_alias_cuenta_identificador_key UNIQUE (alias_cuenta, identificador);

ALTER TABLE ONLY sagab.fin_movimiento_bancario
    ADD CONSTRAINT fin_movimiento_bancario_pkey PRIMARY KEY (id);

ALTER TABLE ONLY sagab.fin_politica_pension
    ADD CONSTRAINT fin_politica_pension_id_periodo_id_rubro_key UNIQUE (id_periodo, id_rubro);

ALTER TABLE ONLY sagab.fin_politica_pension
    ADD CONSTRAINT fin_politica_pension_pkey PRIMARY KEY (id);

ALTER TABLE ONLY sagab.fin_preferencia_notificacion
    ADD CONSTRAINT fin_preferencia_notificacion_pkey PRIMARY KEY (rol);

ALTER TABLE ONLY sagab.fin_trabajo
    ADD CONSTRAINT fin_trabajo_pkey PRIMARY KEY (clave);

ALTER TABLE ONLY sagab.fin_transicion_pago
    ADD CONSTRAINT fin_transicion_pago_pkey PRIMARY KEY (id);

ALTER TABLE ONLY sagab.flyway_schema_history
    ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);

ALTER TABLE ONLY sagab.incidencia_disciplinaria
    ADD CONSTRAINT incidencia_disciplinaria_pkey PRIMARY KEY (id_incidencia);

ALTER TABLE ONLY sagab.ingreso_clase_virtual
    ADD CONSTRAINT ingreso_clase_virtual_id_clase_id_usuario_key UNIQUE (id_clase, id_usuario);

ALTER TABLE ONLY sagab.ingreso_clase_virtual
    ADD CONSTRAINT ingreso_clase_virtual_pkey PRIMARY KEY (id_ingreso);

ALTER TABLE ONLY sagab.materia
    ADD CONSTRAINT materia_codigo_key UNIQUE (codigo);

ALTER TABLE ONLY sagab.materia
    ADD CONSTRAINT materia_pkey PRIMARY KEY (id_materia);

ALTER TABLE ONLY sagab.mensaje_destinatario
    ADD CONSTRAINT mensaje_destinatario_pkey PRIMARY KEY (id_mensaje, id_destinatario);

ALTER TABLE ONLY sagab.mensaje
    ADD CONSTRAINT mensaje_pkey PRIMARY KEY (id_mensaje);

ALTER TABLE ONLY sagab.notificacion
    ADD CONSTRAINT notificacion_pkey PRIMARY KEY (id_notificacion);

ALTER TABLE ONLY sagab.obligacion_pago
    ADD CONSTRAINT obligacion_pago_id_estudiante_id_rubro_mes_key UNIQUE (id_estudiante, id_rubro, mes);

ALTER TABLE ONLY sagab.obligacion_pago
    ADD CONSTRAINT obligacion_pago_pkey PRIMARY KEY (id_obligacion);

ALTER TABLE ONLY sagab.pago
    ADD CONSTRAINT pago_id_movimiento_bancario_key UNIQUE (id_movimiento_bancario);

ALTER TABLE ONLY sagab.pago
    ADD CONSTRAINT pago_numero_recibo_key UNIQUE (numero_recibo);

ALTER TABLE ONLY sagab.pago
    ADD CONSTRAINT pago_pkey PRIMARY KEY (id_pago);

ALTER TABLE sagab.paralelo
    ADD CONSTRAINT paralelo_anio_lectivo_check CHECK (((anio_lectivo)::text ~ '^[0-9]{4}-[0-9]{4}$'::text)) NOT VALID;

ALTER TABLE ONLY sagab.paralelo
    ADD CONSTRAINT paralelo_nivel_seccion_anio_lectivo_key UNIQUE (nivel, seccion, anio_lectivo);

ALTER TABLE ONLY sagab.paralelo
    ADD CONSTRAINT paralelo_pkey PRIMARY KEY (id_paralelo);

ALTER TABLE sagab.paralelo
    ADD CONSTRAINT paralelo_seccion_check CHECK (((seccion)::text ~ '^[A-Z]$'::text)) NOT VALID;

ALTER TABLE ONLY sagab.periodo_academico
    ADD CONSTRAINT periodo_academico_nombre_anio_lectivo_key UNIQUE (nombre, anio_lectivo);

ALTER TABLE ONLY sagab.periodo_academico
    ADD CONSTRAINT periodo_academico_pkey PRIMARY KEY (id_periodo);

ALTER TABLE ONLY sagab.permiso
    ADD CONSTRAINT permiso_codigo_key UNIQUE (codigo);

ALTER TABLE ONLY sagab.permiso
    ADD CONSTRAINT permiso_pkey PRIMARY KEY (id_permiso);

ALTER TABLE ONLY sagab.recordatorio_clase_virtual
    ADD CONSTRAINT recordatorio_clase_virtual_id_clase_id_destinatario_version_key UNIQUE (id_clase, id_destinatario, version_clase);

ALTER TABLE ONLY sagab.recordatorio_clase_virtual
    ADD CONSTRAINT recordatorio_clase_virtual_pkey PRIMARY KEY (id_recordatorio);

ALTER TABLE ONLY sagab.recordatorio_evaluacion
    ADD CONSTRAINT recordatorio_evaluacion_id_evaluacion_id_destinatario_tipo_key UNIQUE (id_evaluacion, id_destinatario, tipo);

ALTER TABLE ONLY sagab.recordatorio_evaluacion
    ADD CONSTRAINT recordatorio_evaluacion_pkey PRIMARY KEY (id);

ALTER TABLE ONLY sagab.recurso_academico
    ADD CONSTRAINT recurso_academico_pkey PRIMARY KEY (id_recurso);

ALTER TABLE ONLY sagab.refresh_token
    ADD CONSTRAINT refresh_token_pkey PRIMARY KEY (id_token);

ALTER TABLE ONLY sagab.refresh_token
    ADD CONSTRAINT refresh_token_token_hash_key UNIQUE (token_hash);

ALTER TABLE ONLY sagab.representante
    ADD CONSTRAINT representante_id_usuario_key UNIQUE (id_usuario);

ALTER TABLE ONLY sagab.representante
    ADD CONSTRAINT representante_pkey PRIMARY KEY (id_representante);

ALTER TABLE ONLY sagab.rol
    ADD CONSTRAINT rol_codigo_key UNIQUE (codigo);

ALTER TABLE ONLY sagab.rol_permiso
    ADD CONSTRAINT rol_permiso_pkey PRIMARY KEY (id_rol, id_permiso);

ALTER TABLE ONLY sagab.rol
    ADD CONSTRAINT rol_pkey PRIMARY KEY (id_rol);

ALTER TABLE ONLY sagab.rubro
    ADD CONSTRAINT rubro_pkey PRIMARY KEY (id_rubro);

ALTER TABLE ONLY sagab.seguimiento_dece_historial
    ADD CONSTRAINT seguimiento_dece_historial_pkey PRIMARY KEY (id_historial);

ALTER TABLE ONLY sagab.seguimiento_dece
    ADD CONSTRAINT seguimiento_dece_id_estudiante_key UNIQUE (id_estudiante);

ALTER TABLE ONLY sagab.seguimiento_dece_mensaje
    ADD CONSTRAINT seguimiento_dece_mensaje_id_mensaje_key UNIQUE (id_mensaje);

ALTER TABLE ONLY sagab.seguimiento_dece_mensaje
    ADD CONSTRAINT seguimiento_dece_mensaje_pkey PRIMARY KEY (id_seguimiento_mensaje);

ALTER TABLE ONLY sagab.seguimiento_dece
    ADD CONSTRAINT seguimiento_dece_pkey PRIMARY KEY (id_seguimiento);

ALTER TABLE ONLY sagab.solicitud_cambio_nota
    ADD CONSTRAINT solicitud_cambio_nota_pkey PRIMARY KEY (id_solicitud);

ALTER TABLE ONLY sagab.tarea_adjunto
    ADD CONSTRAINT tarea_adjunto_pkey PRIMARY KEY (id_adjunto);

ALTER TABLE ONLY sagab.tarea
    ADD CONSTRAINT tarea_pkey PRIMARY KEY (id_tarea);

ALTER TABLE ONLY sagab.token_credencial
    ADD CONSTRAINT token_credencial_pkey PRIMARY KEY (id_token);

ALTER TABLE ONLY sagab.token_credencial
    ADD CONSTRAINT token_credencial_token_hash_key UNIQUE (token_hash);

ALTER TABLE ONLY sagab.usuario
    ADD CONSTRAINT usuario_cedula_key UNIQUE (cedula);

ALTER TABLE ONLY sagab.usuario
    ADD CONSTRAINT usuario_email_key UNIQUE (email);

ALTER TABLE ONLY sagab.usuario
    ADD CONSTRAINT usuario_pkey PRIMARY KEY (id_usuario);

ALTER TABLE ONLY sagab.usuario_rol
    ADD CONSTRAINT usuario_rol_pkey PRIMARY KEY (id_usuario, id_rol);

ALTER TABLE ONLY sagab.usuario
    ADD CONSTRAINT usuario_username_key UNIQUE (username);

ALTER TABLE ONLY sagab.usuario
    ADD CONSTRAINT usuario_uuid_key UNIQUE (uuid);

CREATE INDEX idx_audit_datos_gin ON ONLY auditoria.registro_cambio USING gin (datos_despues jsonb_path_ops);

CREATE INDEX idx_audit_fila ON ONLY auditoria.registro_cambio USING btree (tabla, id_fila);

CREATE INDEX idx_audit_tabla_fecha ON ONLY auditoria.registro_cambio USING btree (tabla, ejecutado_en DESC);

CREATE INDEX idx_audit_usuario_app ON ONLY auditoria.registro_cambio USING btree (usuario_app, ejecutado_en DESC);

CREATE INDEX idx_evento_seg_fecha ON auditoria.evento_seguridad USING btree (ejecutado_en DESC);

CREATE INDEX idx_evento_seg_usuario ON auditoria.evento_seguridad USING btree (usuario_app, ejecutado_en DESC);

CREATE INDEX registro_cambio_2026_07_datos_despues_idx ON auditoria.registro_cambio_2026_07 USING gin (datos_despues jsonb_path_ops);

CREATE INDEX registro_cambio_2026_07_tabla_ejecutado_en_idx ON auditoria.registro_cambio_2026_07 USING btree (tabla, ejecutado_en DESC);

CREATE INDEX registro_cambio_2026_07_tabla_id_fila_idx ON auditoria.registro_cambio_2026_07 USING btree (tabla, id_fila);

CREATE INDEX registro_cambio_2026_07_usuario_app_ejecutado_en_idx ON auditoria.registro_cambio_2026_07 USING btree (usuario_app, ejecutado_en DESC);

CREATE INDEX registro_cambio_2026_08_datos_despues_idx ON auditoria.registro_cambio_2026_08 USING gin (datos_despues jsonb_path_ops);

CREATE INDEX registro_cambio_2026_08_tabla_ejecutado_en_idx ON auditoria.registro_cambio_2026_08 USING btree (tabla, ejecutado_en DESC);

CREATE INDEX registro_cambio_2026_08_tabla_id_fila_idx ON auditoria.registro_cambio_2026_08 USING btree (tabla, id_fila);

CREATE INDEX registro_cambio_2026_08_usuario_app_ejecutado_en_idx ON auditoria.registro_cambio_2026_08 USING btree (usuario_app, ejecutado_en DESC);

CREATE INDEX registro_cambio_2026_09_datos_despues_idx ON auditoria.registro_cambio_2026_09 USING gin (datos_despues jsonb_path_ops);

CREATE INDEX registro_cambio_2026_09_tabla_ejecutado_en_idx ON auditoria.registro_cambio_2026_09 USING btree (tabla, ejecutado_en DESC);

CREATE INDEX registro_cambio_2026_09_tabla_id_fila_idx ON auditoria.registro_cambio_2026_09 USING btree (tabla, id_fila);

CREATE INDEX registro_cambio_2026_09_usuario_app_ejecutado_en_idx ON auditoria.registro_cambio_2026_09 USING btree (usuario_app, ejecutado_en DESC);

CREATE INDEX registro_cambio_2027_02_datos_despues_idx ON auditoria.registro_cambio_2027_02 USING gin (datos_despues jsonb_path_ops);

CREATE INDEX registro_cambio_2027_02_tabla_ejecutado_en_idx ON auditoria.registro_cambio_2027_02 USING btree (tabla, ejecutado_en DESC);

CREATE INDEX registro_cambio_2027_02_tabla_id_fila_idx ON auditoria.registro_cambio_2027_02 USING btree (tabla, id_fila);

CREATE INDEX registro_cambio_2027_02_usuario_app_ejecutado_en_idx ON auditoria.registro_cambio_2027_02 USING btree (usuario_app, ejecutado_en DESC);

CREATE INDEX registro_cambio_default_datos_despues_idx ON auditoria.registro_cambio_default USING gin (datos_despues jsonb_path_ops);

CREATE INDEX registro_cambio_default_tabla_ejecutado_en_idx ON auditoria.registro_cambio_default USING btree (tabla, ejecutado_en DESC);

CREATE INDEX registro_cambio_default_tabla_id_fila_idx ON auditoria.registro_cambio_default USING btree (tabla, id_fila);

CREATE INDEX registro_cambio_default_usuario_app_ejecutado_en_idx ON auditoria.registro_cambio_default USING btree (usuario_app, ejecutado_en DESC);

CREATE INDEX flyway_schema_history_s_idx ON sagab.flyway_schema_history USING btree (success);

CREATE INDEX idx_asignacion_docente_id_docente ON sagab.asignacion_docente USING btree (id_docente);

CREATE INDEX idx_asistencia_estudiante_fecha ON sagab.asistencia USING btree (id_estudiante, fecha DESC);

CREATE INDEX idx_asistencia_fecha_estado ON sagab.asistencia USING btree (fecha, estado);

CREATE INDEX idx_asistencia_injustificada ON sagab.asistencia USING btree (id_estudiante, fecha) WHERE (estado = 'AUSENCIA_INJUSTIFICADA'::sagab.estado_asistencia);

CREATE INDEX idx_asistencia_paralelo_fecha ON sagab.asistencia USING btree (id_paralelo, fecha);

CREATE INDEX idx_calificacion_asignacion ON sagab.calificacion USING btree (id_asignacion, parcial);

CREATE INDEX idx_calificacion_estudiante ON sagab.calificacion USING btree (id_estudiante, id_asignacion);

CREATE INDEX idx_calificacion_riesgo ON sagab.calificacion USING btree (id_estudiante) WHERE (promedio < (7)::numeric);

CREATE INDEX idx_clase_virtual_asignacion_inicio ON sagab.clase_virtual USING btree (id_asignacion, inicio);

CREATE INDEX idx_clase_virtual_inicio ON sagab.clase_virtual USING btree (inicio);

CREATE INDEX idx_entrega_estado ON sagab.entrega_tarea USING btree (id_tarea, estado);

CREATE INDEX idx_entrega_estudiante ON sagab.entrega_tarea USING btree (id_estudiante);

CREATE INDEX idx_estudiante_nombre_trgm ON sagab.estudiante USING gin (((((apellidos)::text || ' '::text) || (nombres)::text)) sagab.gin_trgm_ops);

CREATE INDEX idx_estudiante_paralelo ON sagab.estudiante USING btree (id_paralelo) WHERE activo;

CREATE INDEX idx_estudiante_representante ON sagab.estudiante USING btree (id_representante);

CREATE INDEX idx_estudiante_usuario ON sagab.estudiante USING btree (id_usuario);

CREATE INDEX idx_eval_archivo_evaluacion ON sagab.evaluacion_archivo USING btree (id_evaluacion);

CREATE INDEX idx_eval_archivo_intento ON sagab.evaluacion_archivo USING btree (id_intento);

CREATE INDEX idx_eval_intento_evaluacion ON sagab.evaluacion_intento USING btree (id_evaluacion, id_entrega);

CREATE INDEX idx_eval_intento_vence ON sagab.evaluacion_intento USING btree (vence_en) WHERE ((estado)::text = 'EN_CURSO'::text);

CREATE INDEX idx_eval_participante_evaluacion ON sagab.evaluacion_participante USING btree (id_evaluacion);

CREATE INDEX idx_eval_participante_por_cerrar ON sagab.evaluacion_participante USING btree (id_evaluacion, id_entrega) WHERE (finalizado_en IS NULL);

CREATE INDEX idx_evaluacion_asignacion ON sagab.evaluacion USING btree (id_asignacion, creado_en DESC);

CREATE INDEX idx_evento_calendario_adjunto_evento ON sagab.evento_calendario_adjunto USING btree (id_evento);

CREATE INDEX idx_evento_calendario_rango ON sagab.evento_calendario USING btree (inicio, fin);

CREATE INDEX idx_evento_calendario_visible ON sagab.evento_calendario USING btree (estado, publicar_en, inicio);

CREATE INDEX idx_fin_analisis_proximo ON sagab.fin_analisis_comprobante USING btree (proximo_intento) WHERE ((estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'ERROR'::character varying])::text[]));

CREATE INDEX idx_fin_movimiento_estado ON sagab.fin_movimiento_bancario USING btree (estado, fecha, id);

CREATE INDEX idx_fin_trabajo_proximo ON sagab.fin_trabajo USING btree (proximo_intento) WHERE ((estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'ERROR'::character varying])::text[]));

CREATE INDEX idx_fin_transicion_pago ON sagab.fin_transicion_pago USING btree (id_pago, id);

CREATE INDEX idx_incidencia_estado ON sagab.incidencia_disciplinaria USING btree (estado) WHERE (estado = ANY (ARRAY['REGISTRADA'::sagab.estado_incidencia, 'EN_SEGUIMIENTO'::sagab.estado_incidencia]));

CREATE INDEX idx_incidencia_estudiante ON sagab.incidencia_disciplinaria USING btree (id_estudiante, fecha_incidente DESC);

CREATE INDEX idx_mensaje_remitente ON sagab.mensaje USING btree (id_remitente, enviado_en DESC);

CREATE INDEX idx_msg_dest_noleido ON sagab.mensaje_destinatario USING btree (id_destinatario) WHERE (leido_en IS NULL);

CREATE INDEX idx_notificacion_destinatario ON sagab.notificacion USING btree (id_destinatario, creado_en DESC);

CREATE INDEX idx_notificacion_noleida ON sagab.notificacion USING btree (id_destinatario) WHERE (leido_en IS NULL);

CREATE INDEX idx_obligacion_estudiante ON sagab.obligacion_pago USING btree (id_estudiante, estado);

CREATE INDEX idx_obligacion_vencimiento ON sagab.obligacion_pago USING btree (fecha_vencimiento) WHERE (estado = ANY (ARRAY['PENDIENTE'::sagab.estado_pago, 'VENCIDO'::sagab.estado_pago]));

CREATE INDEX idx_pago_en_revision ON sagab.pago USING btree (fecha_pago) WHERE (estado_revision = 'EN_REVISION'::sagab.estado_revision_pago);

CREATE INDEX idx_pago_fecha ON sagab.pago USING btree (fecha_pago DESC);

CREATE INDEX idx_pago_obligacion ON sagab.pago USING btree (id_obligacion);

CREATE INDEX idx_recordatorio_clase_pendiente ON sagab.recordatorio_clase_virtual USING btree (proximo_intento) WHERE ((estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'ERROR'::character varying])::text[]));

CREATE INDEX idx_recordatorio_evaluacion_proximo ON sagab.recordatorio_evaluacion USING btree (proximo_intento) WHERE ((estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'ERROR'::character varying])::text[]));

CREATE INDEX idx_recurso_asignacion ON sagab.recurso_academico USING btree (id_asignacion, tipo);

CREATE INDEX idx_recurso_asignacion_semana ON sagab.recurso_academico USING btree (id_asignacion, semana);

CREATE INDEX idx_recurso_fecha_limite ON sagab.recurso_academico USING btree (fecha_limite) WHERE (fecha_limite IS NOT NULL);

CREATE INDEX idx_refresh_token_expira ON sagab.refresh_token USING btree (expira_en) WHERE (NOT revocado);

CREATE INDEX idx_refresh_token_usuario ON sagab.refresh_token USING btree (id_usuario) WHERE (NOT revocado);

CREATE INDEX idx_seguimiento_dece_estado ON sagab.seguimiento_dece USING btree (estado, actualizado_en DESC) WHERE (eliminado = false);

CREATE INDEX idx_seguimiento_dece_registrado_por ON sagab.seguimiento_dece USING btree (registrado_por);

CREATE INDEX idx_seguimiento_historial_seguimiento ON sagab.seguimiento_dece_historial USING btree (id_seguimiento, cambiado_en DESC);

CREATE INDEX idx_seguimiento_mensaje_seguimiento ON sagab.seguimiento_dece_mensaje USING btree (id_seguimiento, creado_en DESC);

CREATE INDEX idx_solicitud_nota_docente_fecha ON sagab.solicitud_cambio_nota USING btree (solicitado_por, solicitado_en DESC);

CREATE INDEX idx_solicitud_nota_estado_fecha ON sagab.solicitud_cambio_nota USING btree (estado, solicitado_en DESC);

CREATE INDEX idx_tarea_adjunto_tarea ON sagab.tarea_adjunto USING btree (id_tarea);

CREATE INDEX idx_tarea_asignacion_parcial ON sagab.tarea USING btree (id_asignacion, parcial);

CREATE INDEX idx_token_credencial_expira_activo ON sagab.token_credencial USING btree (expira_en) WHERE ((usado_en IS NULL) AND (revocado_en IS NULL));

CREATE INDEX idx_usuario_cuentas_vigentes ON sagab.usuario USING btree (id_usuario) WHERE (eliminada_en IS NULL);

CREATE INDEX idx_usuario_estado ON sagab.usuario USING btree (estado) WHERE (estado <> 'ACTIVO'::sagab.estado_usuario);

CREATE UNIQUE INDEX uq_eval_intento_activo ON sagab.evaluacion_intento USING btree (id_entrega) WHERE ((estado)::text = 'EN_CURSO'::text);

CREATE UNIQUE INDEX uq_pago_comprobante_hash_obligacion ON sagab.pago USING btree (id_obligacion, comprobante_hash) WHERE (comprobante_hash IS NOT NULL);

CREATE UNIQUE INDEX uq_pago_operacion ON sagab.pago USING btree (id_obligacion, registrado_por, clave_idempotencia) WHERE (clave_idempotencia IS NOT NULL);

CREATE UNIQUE INDEX uq_solicitud_nota_pendiente_entrega ON sagab.solicitud_cambio_nota USING btree (id_entrega) WHERE (estado = 'PENDIENTE'::sagab.estado_solicitud_nota);

CREATE UNIQUE INDEX uq_token_credencial_activo_usuario_tipo ON sagab.token_credencial USING btree (id_usuario, tipo) WHERE ((usado_en IS NULL) AND (revocado_en IS NULL));

CREATE UNIQUE INDEX uq_usuario_username_lower ON sagab.usuario USING btree (lower((username)::text)) WHERE (username IS NOT NULL);

ALTER INDEX auditoria.idx_audit_datos_gin ATTACH PARTITION auditoria.registro_cambio_2026_07_datos_despues_idx;

ALTER INDEX auditoria.registro_cambio_pkey ATTACH PARTITION auditoria.registro_cambio_2026_07_pkey;

ALTER INDEX auditoria.idx_audit_tabla_fecha ATTACH PARTITION auditoria.registro_cambio_2026_07_tabla_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_fila ATTACH PARTITION auditoria.registro_cambio_2026_07_tabla_id_fila_idx;

ALTER INDEX auditoria.idx_audit_usuario_app ATTACH PARTITION auditoria.registro_cambio_2026_07_usuario_app_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_datos_gin ATTACH PARTITION auditoria.registro_cambio_2026_08_datos_despues_idx;

ALTER INDEX auditoria.registro_cambio_pkey ATTACH PARTITION auditoria.registro_cambio_2026_08_pkey;

ALTER INDEX auditoria.idx_audit_tabla_fecha ATTACH PARTITION auditoria.registro_cambio_2026_08_tabla_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_fila ATTACH PARTITION auditoria.registro_cambio_2026_08_tabla_id_fila_idx;

ALTER INDEX auditoria.idx_audit_usuario_app ATTACH PARTITION auditoria.registro_cambio_2026_08_usuario_app_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_datos_gin ATTACH PARTITION auditoria.registro_cambio_2026_09_datos_despues_idx;

ALTER INDEX auditoria.registro_cambio_pkey ATTACH PARTITION auditoria.registro_cambio_2026_09_pkey;

ALTER INDEX auditoria.idx_audit_tabla_fecha ATTACH PARTITION auditoria.registro_cambio_2026_09_tabla_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_fila ATTACH PARTITION auditoria.registro_cambio_2026_09_tabla_id_fila_idx;

ALTER INDEX auditoria.idx_audit_usuario_app ATTACH PARTITION auditoria.registro_cambio_2026_09_usuario_app_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_datos_gin ATTACH PARTITION auditoria.registro_cambio_2027_02_datos_despues_idx;

ALTER INDEX auditoria.registro_cambio_pkey ATTACH PARTITION auditoria.registro_cambio_2027_02_pkey;

ALTER INDEX auditoria.idx_audit_tabla_fecha ATTACH PARTITION auditoria.registro_cambio_2027_02_tabla_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_fila ATTACH PARTITION auditoria.registro_cambio_2027_02_tabla_id_fila_idx;

ALTER INDEX auditoria.idx_audit_usuario_app ATTACH PARTITION auditoria.registro_cambio_2027_02_usuario_app_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_datos_gin ATTACH PARTITION auditoria.registro_cambio_default_datos_despues_idx;

ALTER INDEX auditoria.registro_cambio_pkey ATTACH PARTITION auditoria.registro_cambio_default_pkey;

ALTER INDEX auditoria.idx_audit_tabla_fecha ATTACH PARTITION auditoria.registro_cambio_default_tabla_ejecutado_en_idx;

ALTER INDEX auditoria.idx_audit_fila ATTACH PARTITION auditoria.registro_cambio_default_tabla_id_fila_idx;

ALTER INDEX auditoria.idx_audit_usuario_app ATTACH PARTITION auditoria.registro_cambio_default_usuario_app_ejecutado_en_idx;

CREATE TRIGGER trg_inmutable_cambios BEFORE DELETE OR UPDATE ON auditoria.registro_cambio FOR EACH ROW EXECUTE FUNCTION auditoria.fn_bloquear();

CREATE TRIGGER trg_inmutable_eventos BEFORE DELETE OR UPDATE ON auditoria.evento_seguridad FOR EACH ROW EXECUTE FUNCTION auditoria.fn_bloquear();

CREATE TRIGGER trg_audit_asignacion_docente AFTER INSERT OR DELETE OR UPDATE ON sagab.asignacion_docente FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_asignacion');

CREATE TRIGGER trg_audit_asistencia AFTER INSERT OR DELETE OR UPDATE ON sagab.asistencia FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_asistencia');

CREATE TRIGGER trg_audit_calificacion AFTER INSERT OR DELETE OR UPDATE ON sagab.calificacion FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_calificacion');

CREATE TRIGGER trg_audit_clase_virtual AFTER INSERT OR DELETE OR UPDATE ON sagab.clase_virtual FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_clase_virtual();

CREATE TRIGGER trg_audit_docente AFTER INSERT OR DELETE OR UPDATE ON sagab.docente FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_docente');

CREATE TRIGGER trg_audit_entrega_nota AFTER UPDATE OF nota ON sagab.entrega_tarea FOR EACH ROW WHEN ((old.nota IS DISTINCT FROM new.nota)) EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_entrega');

CREATE TRIGGER trg_audit_entrega_tarea AFTER INSERT OR DELETE OR UPDATE ON sagab.entrega_tarea FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_entrega');

CREATE TRIGGER trg_audit_estudiante AFTER INSERT OR DELETE OR UPDATE ON sagab.estudiante FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_estudiante');

CREATE TRIGGER trg_audit_evaluacion AFTER INSERT OR DELETE OR UPDATE ON sagab.evaluacion FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_evaluacion');

CREATE TRIGGER trg_audit_evaluacion_archivo AFTER INSERT OR DELETE OR UPDATE ON sagab.evaluacion_archivo FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_archivo');

CREATE TRIGGER trg_audit_evaluacion_intento AFTER INSERT OR DELETE OR UPDATE ON sagab.evaluacion_intento FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_intento');

CREATE TRIGGER trg_audit_evaluacion_job AFTER INSERT OR UPDATE ON sagab.evaluacion_job FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_automatizacion('id_recurso');

CREATE TRIGGER trg_audit_evaluacion_participante AFTER INSERT OR DELETE OR UPDATE ON sagab.evaluacion_participante FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_entrega');

CREATE TRIGGER trg_audit_evento_calendario AFTER INSERT OR DELETE OR UPDATE ON sagab.evento_calendario FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_evento');

CREATE TRIGGER trg_audit_evento_calendario_adjunto AFTER INSERT OR DELETE OR UPDATE ON sagab.evento_calendario_adjunto FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_adjunto');

CREATE TRIGGER trg_audit_fin_analisis AFTER INSERT OR UPDATE ON sagab.fin_analisis_comprobante FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_automatizacion('id_pago');

CREATE TRIGGER trg_audit_fin_trabajo AFTER INSERT OR UPDATE ON sagab.fin_trabajo FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_automatizacion('clave');

CREATE TRIGGER trg_audit_incidencia_disciplinaria AFTER INSERT OR DELETE OR UPDATE ON sagab.incidencia_disciplinaria FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_incidencia');

CREATE TRIGGER trg_audit_mensaje AFTER INSERT OR DELETE OR UPDATE ON sagab.mensaje FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_mensaje');

CREATE TRIGGER trg_audit_notificacion AFTER INSERT OR DELETE OR UPDATE ON sagab.notificacion FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_notificacion');

CREATE TRIGGER trg_audit_obligacion_pago AFTER INSERT OR DELETE OR UPDATE ON sagab.obligacion_pago FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_obligacion');

CREATE TRIGGER trg_audit_pago AFTER INSERT OR DELETE OR UPDATE ON sagab.pago FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_pago');

CREATE TRIGGER trg_audit_recordatorio_evaluacion AFTER INSERT OR UPDATE ON sagab.recordatorio_evaluacion FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_automatizacion('id');

CREATE TRIGGER trg_audit_recurso_academico AFTER INSERT OR DELETE OR UPDATE ON sagab.recurso_academico FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_recurso');

CREATE TRIGGER trg_audit_representante AFTER INSERT OR DELETE OR UPDATE ON sagab.representante FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_representante');

CREATE TRIGGER trg_audit_rubro AFTER INSERT OR DELETE OR UPDATE ON sagab.rubro FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_rubro');

CREATE TRIGGER trg_audit_seguimiento_dece AFTER INSERT OR DELETE OR UPDATE ON sagab.seguimiento_dece FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_seguimiento');

CREATE TRIGGER trg_audit_seguimiento_dece_historial AFTER INSERT OR DELETE OR UPDATE ON sagab.seguimiento_dece_historial FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_historial');

CREATE TRIGGER trg_audit_seguimiento_dece_mensaje AFTER INSERT OR DELETE OR UPDATE ON sagab.seguimiento_dece_mensaje FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_seguimiento_mensaje');

CREATE TRIGGER trg_audit_solicitud_cambio_nota AFTER INSERT OR DELETE OR UPDATE ON sagab.solicitud_cambio_nota FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_solicitud');

CREATE TRIGGER trg_audit_solicitud_valores AFTER INSERT OR UPDATE ON sagab.solicitud_cambio_nota FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_solicitud');

CREATE TRIGGER trg_audit_tarea AFTER INSERT OR DELETE OR UPDATE ON sagab.tarea FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_tarea');

CREATE TRIGGER trg_audit_tarea_adjunto AFTER INSERT OR DELETE OR UPDATE ON sagab.tarea_adjunto FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_adjunto');

CREATE TRIGGER trg_audit_token_credencial AFTER INSERT OR DELETE OR UPDATE ON sagab.token_credencial FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_token');

CREATE TRIGGER trg_audit_usuario AFTER INSERT OR DELETE OR UPDATE ON sagab.usuario FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_usuario');

CREATE TRIGGER trg_audit_usuario_rol AFTER INSERT OR DELETE OR UPDATE ON sagab.usuario_rol FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar('id_usuario');

CREATE TRIGGER trg_fin_beneficio_auditoria AFTER INSERT OR UPDATE ON sagab.fin_beneficio FOR EACH ROW EXECUTE FUNCTION sagab.fn_auditar_finanzas();

CREATE TRIGGER trg_fin_historial_inmutable BEFORE DELETE OR UPDATE ON sagab.fin_historial FOR EACH ROW EXECUTE FUNCTION sagab.fn_fin_historial_inmutable();

CREATE TRIGGER trg_fin_importacion_auditoria AFTER INSERT ON sagab.fin_importacion_bancaria FOR EACH ROW EXECUTE FUNCTION sagab.fn_auditar_finanzas();

CREATE TRIGGER trg_fin_movimiento_auditoria AFTER INSERT OR UPDATE ON sagab.fin_movimiento_bancario FOR EACH ROW EXECUTE FUNCTION sagab.fn_auditar_finanzas();

CREATE TRIGGER trg_fin_politica_auditoria AFTER INSERT OR UPDATE ON sagab.fin_politica_pension FOR EACH ROW EXECUTE FUNCTION sagab.fn_auditar_finanzas();

CREATE TRIGGER trg_fin_transicion_inmutable BEFORE DELETE OR UPDATE ON sagab.fin_transicion_pago FOR EACH ROW EXECUTE FUNCTION sagab.fn_fin_historial_inmutable();

CREATE TRIGGER trg_proteger_borrado_super_admin BEFORE DELETE ON sagab.usuario FOR EACH ROW EXECUTE FUNCTION sagab.fn_proteger_cuenta_super_admin();

CREATE TRIGGER trg_proteger_estado_super_admin BEFORE UPDATE OF estado, eliminada_en ON sagab.usuario FOR EACH ROW EXECUTE FUNCTION sagab.fn_proteger_cuenta_super_admin();

CREATE TRIGGER trg_proteger_rol_super_admin BEFORE INSERT OR DELETE OR UPDATE ON sagab.usuario_rol FOR EACH ROW EXECUTE FUNCTION sagab.fn_proteger_rol_super_admin();

CREATE TRIGGER trg_touch_asistencia BEFORE UPDATE ON sagab.asistencia FOR EACH ROW EXECUTE FUNCTION sagab.fn_touch_actualizado();

CREATE TRIGGER trg_touch_calificacion BEFORE UPDATE ON sagab.calificacion FOR EACH ROW EXECUTE FUNCTION sagab.fn_touch_actualizado();

CREATE TRIGGER trg_touch_estudiante BEFORE UPDATE ON sagab.estudiante FOR EACH ROW EXECUTE FUNCTION sagab.fn_touch_actualizado();

CREATE TRIGGER trg_touch_evento_calendario BEFORE UPDATE ON sagab.evento_calendario FOR EACH ROW EXECUTE FUNCTION sagab.fn_touch_actualizado();

CREATE TRIGGER trg_touch_incidencia_disciplinaria BEFORE UPDATE ON sagab.incidencia_disciplinaria FOR EACH ROW EXECUTE FUNCTION sagab.fn_touch_actualizado();

CREATE TRIGGER trg_touch_seguimiento_dece BEFORE UPDATE ON sagab.seguimiento_dece FOR EACH ROW EXECUTE FUNCTION sagab.fn_touch_actualizado();

CREATE TRIGGER trg_touch_usuario BEFORE UPDATE ON sagab.usuario FOR EACH ROW EXECUTE FUNCTION sagab.fn_touch_actualizado();

CREATE TRIGGER trg_validar_pago_bancario BEFORE INSERT OR UPDATE ON sagab.pago FOR EACH ROW EXECUTE FUNCTION sagab.fn_validar_pago_bancario();

CREATE TRIGGER trg_validar_suma_pagos BEFORE INSERT OR UPDATE ON sagab.pago FOR EACH ROW EXECUTE FUNCTION sagab.fn_validar_suma_pagos();

ALTER TABLE ONLY sagab.asignacion_docente
    ADD CONSTRAINT asignacion_docente_id_docente_fkey FOREIGN KEY (id_docente) REFERENCES sagab.docente(id_docente);

ALTER TABLE ONLY sagab.asignacion_docente
    ADD CONSTRAINT asignacion_docente_id_materia_fkey FOREIGN KEY (id_materia) REFERENCES sagab.materia(id_materia);

ALTER TABLE ONLY sagab.asignacion_docente
    ADD CONSTRAINT asignacion_docente_id_paralelo_fkey FOREIGN KEY (id_paralelo) REFERENCES sagab.paralelo(id_paralelo);

ALTER TABLE ONLY sagab.asignacion_docente
    ADD CONSTRAINT asignacion_docente_id_periodo_fkey FOREIGN KEY (id_periodo) REFERENCES sagab.periodo_academico(id_periodo);

ALTER TABLE ONLY sagab.asistencia
    ADD CONSTRAINT asistencia_id_estudiante_fkey FOREIGN KEY (id_estudiante) REFERENCES sagab.estudiante(id_estudiante);

ALTER TABLE ONLY sagab.asistencia
    ADD CONSTRAINT asistencia_id_paralelo_fkey FOREIGN KEY (id_paralelo) REFERENCES sagab.paralelo(id_paralelo);

ALTER TABLE ONLY sagab.asistencia
    ADD CONSTRAINT asistencia_registrado_por_fkey FOREIGN KEY (registrado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.calificacion
    ADD CONSTRAINT calificacion_id_asignacion_fkey FOREIGN KEY (id_asignacion) REFERENCES sagab.asignacion_docente(id_asignacion);

ALTER TABLE ONLY sagab.calificacion
    ADD CONSTRAINT calificacion_id_estudiante_fkey FOREIGN KEY (id_estudiante) REFERENCES sagab.estudiante(id_estudiante);

ALTER TABLE ONLY sagab.calificacion
    ADD CONSTRAINT calificacion_registrado_por_fkey FOREIGN KEY (registrado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.clase_virtual
    ADD CONSTRAINT clase_virtual_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.clase_virtual
    ADD CONSTRAINT clase_virtual_id_asignacion_fkey FOREIGN KEY (id_asignacion) REFERENCES sagab.asignacion_docente(id_asignacion);

ALTER TABLE ONLY sagab.docente
    ADD CONSTRAINT docente_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.entrega_tarea
    ADD CONSTRAINT entrega_tarea_id_estudiante_fkey FOREIGN KEY (id_estudiante) REFERENCES sagab.estudiante(id_estudiante);

ALTER TABLE ONLY sagab.entrega_tarea
    ADD CONSTRAINT entrega_tarea_id_tarea_fkey FOREIGN KEY (id_tarea) REFERENCES sagab.tarea(id_tarea);

ALTER TABLE ONLY sagab.entrega_tarea
    ADD CONSTRAINT entrega_tarea_revisado_por_fkey FOREIGN KEY (revisado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.estudiante
    ADD CONSTRAINT estudiante_id_paralelo_fkey FOREIGN KEY (id_paralelo) REFERENCES sagab.paralelo(id_paralelo);

ALTER TABLE ONLY sagab.estudiante
    ADD CONSTRAINT estudiante_id_representante_fkey FOREIGN KEY (id_representante) REFERENCES sagab.representante(id_representante);

ALTER TABLE ONLY sagab.estudiante
    ADD CONSTRAINT estudiante_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.evaluacion_archivo
    ADD CONSTRAINT evaluacion_archivo_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.evaluacion_archivo
    ADD CONSTRAINT evaluacion_archivo_id_evaluacion_fkey FOREIGN KEY (id_evaluacion) REFERENCES sagab.evaluacion(id_evaluacion);

ALTER TABLE ONLY sagab.evaluacion_archivo
    ADD CONSTRAINT evaluacion_archivo_id_intento_fkey FOREIGN KEY (id_intento) REFERENCES sagab.evaluacion_intento(id_intento);

ALTER TABLE ONLY sagab.evaluacion
    ADD CONSTRAINT evaluacion_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.evaluacion
    ADD CONSTRAINT evaluacion_id_asignacion_fkey FOREIGN KEY (id_asignacion) REFERENCES sagab.asignacion_docente(id_asignacion);

ALTER TABLE ONLY sagab.evaluacion
    ADD CONSTRAINT evaluacion_id_tarea_fkey FOREIGN KEY (id_tarea) REFERENCES sagab.tarea(id_tarea);

ALTER TABLE ONLY sagab.evaluacion_intento
    ADD CONSTRAINT evaluacion_intento_id_entrega_fkey FOREIGN KEY (id_entrega) REFERENCES sagab.evaluacion_participante(id_entrega);

ALTER TABLE ONLY sagab.evaluacion_intento
    ADD CONSTRAINT evaluacion_intento_id_evaluacion_fkey FOREIGN KEY (id_evaluacion) REFERENCES sagab.evaluacion(id_evaluacion);

ALTER TABLE ONLY sagab.evaluacion_intento
    ADD CONSTRAINT evaluacion_intento_revisado_por_fkey FOREIGN KEY (revisado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.evaluacion_participante
    ADD CONSTRAINT evaluacion_participante_id_entrega_fkey FOREIGN KEY (id_entrega) REFERENCES sagab.entrega_tarea(id_entrega);

ALTER TABLE ONLY sagab.evaluacion_participante
    ADD CONSTRAINT evaluacion_participante_id_evaluacion_fkey FOREIGN KEY (id_evaluacion) REFERENCES sagab.evaluacion(id_evaluacion);

ALTER TABLE ONLY sagab.evento_calendario_adjunto
    ADD CONSTRAINT evento_calendario_adjunto_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.evento_calendario_adjunto
    ADD CONSTRAINT evento_calendario_adjunto_id_evento_fkey FOREIGN KEY (id_evento) REFERENCES sagab.evento_calendario(id_evento) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.evento_calendario
    ADD CONSTRAINT evento_calendario_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.fin_analisis_comprobante
    ADD CONSTRAINT fin_analisis_comprobante_id_pago_fkey FOREIGN KEY (id_pago) REFERENCES sagab.pago(id_pago);

ALTER TABLE ONLY sagab.fin_beneficio
    ADD CONSTRAINT fin_beneficio_autorizado_por_fkey FOREIGN KEY (autorizado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.fin_beneficio
    ADD CONSTRAINT fin_beneficio_id_estudiante_fkey FOREIGN KEY (id_estudiante) REFERENCES sagab.estudiante(id_estudiante);

ALTER TABLE ONLY sagab.fin_beneficio
    ADD CONSTRAINT fin_beneficio_id_politica_fkey FOREIGN KEY (id_politica) REFERENCES sagab.fin_politica_pension(id);

ALTER TABLE ONLY sagab.fin_evento_notificacion
    ADD CONSTRAINT fin_evento_notificacion_id_destinatario_fkey FOREIGN KEY (id_destinatario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.fin_importacion_bancaria
    ADD CONSTRAINT fin_importacion_bancaria_importado_por_fkey FOREIGN KEY (importado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.fin_movimiento_bancario
    ADD CONSTRAINT fin_movimiento_bancario_id_importacion_fkey FOREIGN KEY (id_importacion) REFERENCES sagab.fin_importacion_bancaria(id);

ALTER TABLE ONLY sagab.fin_movimiento_bancario
    ADD CONSTRAINT fin_movimiento_bancario_revisado_por_fkey FOREIGN KEY (revisado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.fin_politica_pension
    ADD CONSTRAINT fin_politica_pension_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.fin_politica_pension
    ADD CONSTRAINT fin_politica_pension_id_periodo_fkey FOREIGN KEY (id_periodo) REFERENCES sagab.periodo_academico(id_periodo);

ALTER TABLE ONLY sagab.fin_politica_pension
    ADD CONSTRAINT fin_politica_pension_id_rubro_fkey FOREIGN KEY (id_rubro) REFERENCES sagab.rubro(id_rubro);

ALTER TABLE ONLY sagab.fin_trabajo
    ADD CONSTRAINT fin_trabajo_id_politica_fkey FOREIGN KEY (id_politica) REFERENCES sagab.fin_politica_pension(id);

ALTER TABLE ONLY sagab.fin_transicion_pago
    ADD CONSTRAINT fin_transicion_pago_id_pago_fkey FOREIGN KEY (id_pago) REFERENCES sagab.pago(id_pago);

ALTER TABLE ONLY sagab.fin_transicion_pago
    ADD CONSTRAINT fin_transicion_pago_responsable_fkey FOREIGN KEY (responsable) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.incidencia_disciplinaria
    ADD CONSTRAINT incidencia_disciplinaria_id_estudiante_fkey FOREIGN KEY (id_estudiante) REFERENCES sagab.estudiante(id_estudiante);

ALTER TABLE ONLY sagab.incidencia_disciplinaria
    ADD CONSTRAINT incidencia_disciplinaria_registrado_por_fkey FOREIGN KEY (registrado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.ingreso_clase_virtual
    ADD CONSTRAINT ingreso_clase_virtual_id_clase_fkey FOREIGN KEY (id_clase) REFERENCES sagab.clase_virtual(id_clase);

ALTER TABLE ONLY sagab.ingreso_clase_virtual
    ADD CONSTRAINT ingreso_clase_virtual_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.mensaje_destinatario
    ADD CONSTRAINT mensaje_destinatario_id_destinatario_fkey FOREIGN KEY (id_destinatario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.mensaje_destinatario
    ADD CONSTRAINT mensaje_destinatario_id_mensaje_fkey FOREIGN KEY (id_mensaje) REFERENCES sagab.mensaje(id_mensaje) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.mensaje
    ADD CONSTRAINT mensaje_id_remitente_fkey FOREIGN KEY (id_remitente) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.notificacion
    ADD CONSTRAINT notificacion_id_calificacion_fkey FOREIGN KEY (id_calificacion) REFERENCES sagab.calificacion(id_calificacion) ON DELETE SET NULL;

ALTER TABLE ONLY sagab.notificacion
    ADD CONSTRAINT notificacion_id_destinatario_fkey FOREIGN KEY (id_destinatario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.obligacion_pago
    ADD CONSTRAINT obligacion_pago_id_estudiante_fkey FOREIGN KEY (id_estudiante) REFERENCES sagab.estudiante(id_estudiante);

ALTER TABLE ONLY sagab.obligacion_pago
    ADD CONSTRAINT obligacion_pago_id_politica_pension_fkey FOREIGN KEY (id_politica_pension) REFERENCES sagab.fin_politica_pension(id);

ALTER TABLE ONLY sagab.obligacion_pago
    ADD CONSTRAINT obligacion_pago_id_rubro_fkey FOREIGN KEY (id_rubro) REFERENCES sagab.rubro(id_rubro);

ALTER TABLE ONLY sagab.pago
    ADD CONSTRAINT pago_id_movimiento_bancario_fkey FOREIGN KEY (id_movimiento_bancario) REFERENCES sagab.fin_movimiento_bancario(id);

ALTER TABLE ONLY sagab.pago
    ADD CONSTRAINT pago_id_obligacion_fkey FOREIGN KEY (id_obligacion) REFERENCES sagab.obligacion_pago(id_obligacion);

ALTER TABLE ONLY sagab.pago
    ADD CONSTRAINT pago_registrado_por_fkey FOREIGN KEY (registrado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.pago
    ADD CONSTRAINT pago_revisado_por_fkey FOREIGN KEY (revisado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.recordatorio_clase_virtual
    ADD CONSTRAINT recordatorio_clase_virtual_id_clase_fkey FOREIGN KEY (id_clase) REFERENCES sagab.clase_virtual(id_clase);

ALTER TABLE ONLY sagab.recordatorio_clase_virtual
    ADD CONSTRAINT recordatorio_clase_virtual_id_destinatario_fkey FOREIGN KEY (id_destinatario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.recordatorio_evaluacion
    ADD CONSTRAINT recordatorio_evaluacion_id_destinatario_fkey FOREIGN KEY (id_destinatario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.recordatorio_evaluacion
    ADD CONSTRAINT recordatorio_evaluacion_id_evaluacion_fkey FOREIGN KEY (id_evaluacion) REFERENCES sagab.evaluacion(id_evaluacion);

ALTER TABLE ONLY sagab.recurso_academico
    ADD CONSTRAINT recurso_academico_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.recurso_academico
    ADD CONSTRAINT recurso_academico_id_asignacion_fkey FOREIGN KEY (id_asignacion) REFERENCES sagab.asignacion_docente(id_asignacion);

ALTER TABLE ONLY sagab.refresh_token
    ADD CONSTRAINT refresh_token_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES sagab.usuario(id_usuario) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.representante
    ADD CONSTRAINT representante_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.rol_permiso
    ADD CONSTRAINT rol_permiso_id_permiso_fkey FOREIGN KEY (id_permiso) REFERENCES sagab.permiso(id_permiso) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.rol_permiso
    ADD CONSTRAINT rol_permiso_id_rol_fkey FOREIGN KEY (id_rol) REFERENCES sagab.rol(id_rol) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.seguimiento_dece_historial
    ADD CONSTRAINT seguimiento_dece_historial_cambiado_por_fkey FOREIGN KEY (cambiado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.seguimiento_dece_historial
    ADD CONSTRAINT seguimiento_dece_historial_id_seguimiento_fkey FOREIGN KEY (id_seguimiento) REFERENCES sagab.seguimiento_dece(id_seguimiento) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.seguimiento_dece
    ADD CONSTRAINT seguimiento_dece_id_estudiante_fkey FOREIGN KEY (id_estudiante) REFERENCES sagab.estudiante(id_estudiante);

ALTER TABLE ONLY sagab.seguimiento_dece_mensaje
    ADD CONSTRAINT seguimiento_dece_mensaje_enviado_por_fkey FOREIGN KEY (enviado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.seguimiento_dece_mensaje
    ADD CONSTRAINT seguimiento_dece_mensaje_id_destinatario_fkey FOREIGN KEY (id_destinatario) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.seguimiento_dece_mensaje
    ADD CONSTRAINT seguimiento_dece_mensaje_id_mensaje_fkey FOREIGN KEY (id_mensaje) REFERENCES sagab.mensaje(id_mensaje) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.seguimiento_dece_mensaje
    ADD CONSTRAINT seguimiento_dece_mensaje_id_seguimiento_fkey FOREIGN KEY (id_seguimiento) REFERENCES sagab.seguimiento_dece(id_seguimiento) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.seguimiento_dece
    ADD CONSTRAINT seguimiento_dece_registrado_por_fkey FOREIGN KEY (registrado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.solicitud_cambio_nota
    ADD CONSTRAINT solicitud_cambio_nota_id_entrega_fkey FOREIGN KEY (id_entrega) REFERENCES sagab.entrega_tarea(id_entrega);

ALTER TABLE ONLY sagab.solicitud_cambio_nota
    ADD CONSTRAINT solicitud_cambio_nota_resuelto_por_fkey FOREIGN KEY (resuelto_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.solicitud_cambio_nota
    ADD CONSTRAINT solicitud_cambio_nota_solicitado_por_fkey FOREIGN KEY (solicitado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.tarea_adjunto
    ADD CONSTRAINT tarea_adjunto_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.tarea_adjunto
    ADD CONSTRAINT tarea_adjunto_id_tarea_fkey FOREIGN KEY (id_tarea) REFERENCES sagab.tarea(id_tarea) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.tarea
    ADD CONSTRAINT tarea_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.tarea
    ADD CONSTRAINT tarea_id_asignacion_fkey FOREIGN KEY (id_asignacion) REFERENCES sagab.asignacion_docente(id_asignacion);

ALTER TABLE ONLY sagab.token_credencial
    ADD CONSTRAINT token_credencial_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES sagab.usuario(id_usuario) ON DELETE SET NULL;

ALTER TABLE ONLY sagab.token_credencial
    ADD CONSTRAINT token_credencial_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES sagab.usuario(id_usuario) ON DELETE CASCADE;

ALTER TABLE ONLY sagab.usuario_rol
    ADD CONSTRAINT usuario_rol_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES sagab.usuario(id_usuario);

ALTER TABLE ONLY sagab.usuario_rol
    ADD CONSTRAINT usuario_rol_id_rol_fkey FOREIGN KEY (id_rol) REFERENCES sagab.rol(id_rol);

ALTER TABLE ONLY sagab.usuario_rol
    ADD CONSTRAINT usuario_rol_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES sagab.usuario(id_usuario) ON DELETE CASCADE;

GRANT USAGE ON SCHEMA auditoria TO sagab_app;
GRANT USAGE ON SCHEMA auditoria TO sagab_auditor;
GRANT USAGE ON SCHEMA auditoria TO sagab_backup;

REVOKE USAGE ON SCHEMA public FROM PUBLIC;

GRANT USAGE ON SCHEMA sagab TO sagab_app;
GRANT USAGE ON SCHEMA sagab TO sagab_auditor;
GRANT USAGE ON SCHEMA sagab TO sagab_backup;

REVOKE ALL ON FUNCTION auditoria.fn_auditar() FROM PUBLIC;

REVOKE ALL ON FUNCTION auditoria.fn_auditar_automatizacion() FROM PUBLIC;

REVOKE ALL ON FUNCTION auditoria.fn_auditar_clase_virtual() FROM PUBLIC;

REVOKE ALL ON FUNCTION auditoria.fn_auditar_evaluacion() FROM PUBLIC;

REVOKE ALL ON FUNCTION auditoria.fn_bloquear() FROM PUBLIC;

REVOKE ALL ON FUNCTION auditoria.fn_crear_particion_siguiente_mes() FROM PUBLIC;
GRANT ALL ON FUNCTION auditoria.fn_crear_particion_siguiente_mes() TO sagab_app;

REVOKE ALL ON FUNCTION auditoria.fn_evaluar_retencion() FROM PUBLIC;
GRANT ALL ON FUNCTION auditoria.fn_evaluar_retencion() TO sagab_auditor;

REVOKE ALL ON FUNCTION auditoria.fn_minimizar_json(p_tabla text, p_datos jsonb) FROM PUBLIC;

REVOKE ALL ON FUNCTION auditoria.fn_preparar_horizonte_particiones(p_meses_adelante integer, p_max_filas_default integer) FROM PUBLIC;

REVOKE ALL ON FUNCTION auditoria.fn_preparar_particion_mes(p_mes date, p_max_filas_default integer) FROM PUBLIC;

REVOKE ALL ON FUNCTION auditoria.fn_redactar_historico(p_antes_de timestamp with time zone, p_limite integer) FROM PUBLIC;

REVOKE ALL ON FUNCTION sagab.fn_auditar_finanzas() FROM PUBLIC;

REVOKE ALL ON FUNCTION sagab.fn_fin_historial_inmutable() FROM PUBLIC;

REVOKE ALL ON FUNCTION sagab.fn_proteger_cuenta_super_admin() FROM PUBLIC;

REVOKE ALL ON FUNCTION sagab.fn_proteger_rol_super_admin() FROM PUBLIC;

REVOKE ALL ON FUNCTION sagab.fn_validar_pago_bancario() FROM PUBLIC;

GRANT SELECT,INSERT ON TABLE auditoria.evento_seguridad TO sagab_app;
GRANT SELECT ON TABLE auditoria.evento_seguridad TO sagab_auditor;
GRANT SELECT ON TABLE auditoria.evento_seguridad TO sagab_backup;

GRANT USAGE ON SEQUENCE auditoria.evento_seguridad_id_evento_seq TO sagab_app;
GRANT SELECT ON SEQUENCE auditoria.evento_seguridad_id_evento_seq TO sagab_backup;

GRANT SELECT ON TABLE auditoria.politica_retencion TO sagab_backup;
GRANT SELECT ON TABLE auditoria.politica_retencion TO sagab_auditor;

GRANT SELECT,INSERT ON TABLE auditoria.registro_cambio TO sagab_app;
GRANT SELECT ON TABLE auditoria.registro_cambio TO sagab_auditor;
GRANT SELECT ON TABLE auditoria.registro_cambio TO sagab_backup;

GRANT USAGE ON SEQUENCE auditoria.registro_cambio_id_registro_seq TO sagab_app;
GRANT SELECT ON SEQUENCE auditoria.registro_cambio_id_registro_seq TO sagab_backup;

GRANT SELECT ON TABLE auditoria.registro_cambio_2026_07 TO sagab_auditor;
GRANT SELECT ON TABLE auditoria.registro_cambio_2026_07 TO sagab_backup;

GRANT SELECT ON TABLE auditoria.registro_cambio_2026_08 TO sagab_auditor;
GRANT SELECT ON TABLE auditoria.registro_cambio_2026_08 TO sagab_backup;

GRANT SELECT ON TABLE auditoria.registro_cambio_2026_09 TO sagab_auditor;
GRANT SELECT ON TABLE auditoria.registro_cambio_2026_09 TO sagab_backup;

GRANT SELECT ON TABLE auditoria.registro_cambio_2027_02 TO sagab_backup;

GRANT SELECT ON TABLE auditoria.registro_cambio_default TO sagab_auditor;
GRANT SELECT ON TABLE auditoria.registro_cambio_default TO sagab_backup;

GRANT SELECT ON TABLE auditoria.v_historial TO sagab_app;
GRANT SELECT ON TABLE auditoria.v_historial TO sagab_auditor;
GRANT SELECT ON TABLE auditoria.v_historial TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.asignacion_docente TO sagab_app;
GRANT SELECT ON TABLE sagab.asignacion_docente TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.asignacion_docente_id_asignacion_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.asistencia TO sagab_app;
GRANT SELECT ON TABLE sagab.asistencia TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.asistencia_id_asistencia_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.calificacion TO sagab_app;
GRANT SELECT ON TABLE sagab.calificacion TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.calificacion_id_calificacion_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.clase_virtual TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.clase_virtual TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.clase_virtual_id_clase_seq TO sagab_backup;
GRANT SELECT,USAGE ON SEQUENCE sagab.clase_virtual_id_clase_seq TO sagab_app;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.docente TO sagab_app;
GRANT SELECT ON TABLE sagab.docente TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.docente_id_docente_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.entrega_tarea TO sagab_app;
GRANT SELECT ON TABLE sagab.entrega_tarea TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.entrega_tarea_id_entrega_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.estudiante TO sagab_app;
GRANT SELECT ON TABLE sagab.estudiante TO sagab_backup;

GRANT USAGE ON SEQUENCE sagab.estudiante_codigo_seq TO sagab_app;
GRANT SELECT ON SEQUENCE sagab.estudiante_codigo_seq TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.estudiante_id_estudiante_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.evaluacion TO sagab_backup;
GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.evaluacion TO sagab_app;

GRANT SELECT ON TABLE sagab.evaluacion_archivo TO sagab_backup;
GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.evaluacion_archivo TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.evaluacion_archivo_id_archivo_seq TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.evaluacion_id_evaluacion_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.evaluacion_intento TO sagab_backup;
GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.evaluacion_intento TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.evaluacion_intento_id_intento_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.evaluacion_job TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.evaluacion_job TO sagab_app;

GRANT SELECT ON TABLE sagab.evaluacion_participante TO sagab_backup;
GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.evaluacion_participante TO sagab_app;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.evento_calendario TO sagab_app;
GRANT SELECT ON TABLE sagab.evento_calendario TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.evento_calendario_adjunto TO sagab_app;
GRANT SELECT ON TABLE sagab.evento_calendario_adjunto TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.evento_calendario_adjunto_id_adjunto_seq TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.evento_calendario_id_evento_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.fin_analisis_comprobante TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.fin_analisis_comprobante TO sagab_app;

GRANT SELECT ON TABLE sagab.fin_beneficio TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.fin_beneficio TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.fin_beneficio_id_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.fin_evento_notificacion TO sagab_backup;
GRANT SELECT,INSERT ON TABLE sagab.fin_evento_notificacion TO sagab_app;

GRANT SELECT ON TABLE sagab.fin_historial TO sagab_backup;
GRANT SELECT ON TABLE sagab.fin_historial TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.fin_historial_id_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.fin_importacion_bancaria TO sagab_backup;
GRANT SELECT,INSERT ON TABLE sagab.fin_importacion_bancaria TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.fin_importacion_bancaria_id_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.fin_movimiento_bancario TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.fin_movimiento_bancario TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.fin_movimiento_bancario_id_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.fin_politica_pension TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.fin_politica_pension TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.fin_politica_pension_id_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.fin_preferencia_notificacion TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.fin_preferencia_notificacion TO sagab_app;

GRANT SELECT ON TABLE sagab.fin_trabajo TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.fin_trabajo TO sagab_app;

GRANT SELECT ON TABLE sagab.fin_transicion_pago TO sagab_backup;
GRANT SELECT,INSERT ON TABLE sagab.fin_transicion_pago TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.fin_transicion_pago_id_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.flyway_schema_history TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.incidencia_disciplinaria TO sagab_app;
GRANT SELECT ON TABLE sagab.incidencia_disciplinaria TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.incidencia_disciplinaria_id_incidencia_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.ingreso_clase_virtual TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.ingreso_clase_virtual TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.ingreso_clase_virtual_id_ingreso_seq TO sagab_backup;
GRANT SELECT,USAGE ON SEQUENCE sagab.ingreso_clase_virtual_id_ingreso_seq TO sagab_app;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.materia TO sagab_app;
GRANT SELECT ON TABLE sagab.materia TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.materia_id_materia_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.mensaje TO sagab_app;
GRANT SELECT ON TABLE sagab.mensaje TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.mensaje_destinatario TO sagab_app;
GRANT SELECT ON TABLE sagab.mensaje_destinatario TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.mensaje_id_mensaje_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.notificacion TO sagab_app;
GRANT SELECT ON TABLE sagab.notificacion TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.notificacion_id_notificacion_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.obligacion_pago TO sagab_app;
GRANT SELECT ON TABLE sagab.obligacion_pago TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.obligacion_pago_id_obligacion_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.pago TO sagab_app;
GRANT SELECT ON TABLE sagab.pago TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.pago_id_pago_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.paralelo TO sagab_app;
GRANT SELECT ON TABLE sagab.paralelo TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.paralelo_id_paralelo_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.periodo_academico TO sagab_app;
GRANT SELECT ON TABLE sagab.periodo_academico TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.periodo_academico_id_periodo_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.permiso TO sagab_app;
GRANT SELECT ON TABLE sagab.permiso TO sagab_auditor;
GRANT SELECT ON TABLE sagab.permiso TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.permiso_id_permiso_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.recordatorio_clase_virtual TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.recordatorio_clase_virtual TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.recordatorio_clase_virtual_id_recordatorio_seq TO sagab_backup;
GRANT SELECT,USAGE ON SEQUENCE sagab.recordatorio_clase_virtual_id_recordatorio_seq TO sagab_app;

GRANT SELECT ON TABLE sagab.recordatorio_evaluacion TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.recordatorio_evaluacion TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.recordatorio_evaluacion_id_seq TO sagab_backup;
GRANT SELECT,USAGE ON SEQUENCE sagab.recordatorio_evaluacion_id_seq TO sagab_app;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.recurso_academico TO sagab_app;
GRANT SELECT ON TABLE sagab.recurso_academico TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.recurso_academico_id_recurso_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.refresh_token TO sagab_app;
GRANT SELECT ON TABLE sagab.refresh_token TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.refresh_token_id_token_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.representante TO sagab_app;
GRANT SELECT ON TABLE sagab.representante TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.representante_id_representante_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.rol TO sagab_app;
GRANT SELECT ON TABLE sagab.rol TO sagab_auditor;
GRANT SELECT ON TABLE sagab.rol TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.rol_id_rol_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.rol_permiso TO sagab_app;
GRANT SELECT ON TABLE sagab.rol_permiso TO sagab_auditor;
GRANT SELECT ON TABLE sagab.rol_permiso TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.rubro TO sagab_app;
GRANT SELECT ON TABLE sagab.rubro TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.rubro_id_rubro_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.seguimiento_dece TO sagab_app;
GRANT SELECT ON TABLE sagab.seguimiento_dece TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.seguimiento_dece_historial TO sagab_app;
GRANT SELECT ON TABLE sagab.seguimiento_dece_historial TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.seguimiento_dece_historial_id_historial_seq TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.seguimiento_dece_id_seguimiento_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.seguimiento_dece_mensaje TO sagab_app;
GRANT SELECT ON TABLE sagab.seguimiento_dece_mensaje TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.seguimiento_dece_mensaje_id_seguimiento_mensaje_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.solicitud_cambio_nota TO sagab_app;
GRANT SELECT ON TABLE sagab.solicitud_cambio_nota TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.solicitud_cambio_nota_id_solicitud_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.tarea TO sagab_app;
GRANT SELECT ON TABLE sagab.tarea TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.tarea_adjunto TO sagab_app;
GRANT SELECT ON TABLE sagab.tarea_adjunto TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.tarea_adjunto_id_adjunto_seq TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.tarea_id_tarea_seq TO sagab_backup;

GRANT SELECT ON TABLE sagab.token_credencial TO sagab_backup;
GRANT SELECT,INSERT,UPDATE ON TABLE sagab.token_credencial TO sagab_app;

GRANT SELECT ON SEQUENCE sagab.token_credencial_id_token_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.usuario TO sagab_app;
GRANT SELECT ON TABLE sagab.usuario TO sagab_backup;

GRANT SELECT ON SEQUENCE sagab.usuario_id_usuario_seq TO sagab_backup;

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE sagab.usuario_rol TO sagab_app;
GRANT SELECT ON TABLE sagab.usuario_rol TO sagab_backup;

ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA auditoria GRANT SELECT ON SEQUENCES TO sagab_backup;

ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA auditoria GRANT SELECT ON TABLES TO sagab_backup;

ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA sagab GRANT USAGE ON SEQUENCES TO sagab_app;

ALTER DEFAULT PRIVILEGES FOR ROLE sagab_migrator IN SCHEMA sagab GRANT SELECT ON SEQUENCES TO sagab_backup;

ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA sagab GRANT SELECT ON SEQUENCES TO sagab_backup;

ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA sagab GRANT SELECT,INSERT,DELETE,UPDATE ON TABLES TO sagab_app;

ALTER DEFAULT PRIVILEGES FOR ROLE sagab_migrator IN SCHEMA sagab GRANT SELECT ON TABLES TO sagab_backup;

ALTER DEFAULT PRIVILEGES FOR ROLE sagab_owner IN SCHEMA sagab GRANT SELECT ON TABLES TO sagab_backup;

-- ── Catálogos que crean las migraciones ──
SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

INSERT INTO auditoria.politica_retencion (categoria, dias_retencion, habilitada, bloqueo_legal, requiere_exportar, aprobado_por, aprobado_en, actualizado_en) VALUES ('REGISTRO_CAMBIO', NULL, false, true, true, NULL, NULL, '2026-12-12 03:03:44.423325+00');
INSERT INTO auditoria.politica_retencion (categoria, dias_retencion, habilitada, bloqueo_legal, requiere_exportar, aprobado_por, aprobado_en, actualizado_en) VALUES ('EVENTO_SEGURIDAD', NULL, false, true, true, NULL, NULL, '2026-12-12 03:03:44.423325+00');
INSERT INTO auditoria.politica_retencion (categoria, dias_retencion, habilitada, bloqueo_legal, requiere_exportar, aprobado_por, aprobado_en, actualizado_en) VALUES ('TOKEN_CREDENCIAL', NULL, false, true, false, NULL, NULL, '2026-12-12 03:03:44.423325+00');

INSERT INTO sagab.fin_preferencia_notificacion (rol, activa) VALUES ('ESTUDIANTE', true);
INSERT INTO sagab.fin_preferencia_notificacion (rol, activa) VALUES ('REPRESENTANTE', true);
INSERT INTO sagab.fin_preferencia_notificacion (rol, activa) VALUES ('ADMIN', true);
INSERT INTO sagab.fin_preferencia_notificacion (rol, activa) VALUES ('SUPER_ADMIN', true);

INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (1, '36', '<< Flyway Baseline >>', 'BASELINE', '<< Flyway Baseline >>', NULL, 'sagab_migrator', now(), 0, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (2, '37', 'credenciales comerciales y roles', 'SQL', 'V37__credenciales_comerciales_y_roles.sql', 839157193, 'sagab_migrator', now(), 57, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (3, '38', 'integridad financiera concurrente', 'SQL', 'V38__integridad_financiera_concurrente.sql', -932349753, 'sagab_migrator', now(), 9, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (4, '39', 'auditoria minima y actor real', 'SQL', 'V39__auditoria_minima_y_actor_real.sql', 1566560434, 'sagab_migrator', now(), 13, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (5, '40', 'retencion y particiones seguras', 'SQL', 'V40__retencion_y_particiones_seguras.sql', 1620304496, 'sagab_migrator', now(), 16, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (6, '41', 'compatibilidad jpa token credencial', 'SQL', 'V41__compatibilidad_jpa_token_credencial.sql', -369706719, 'sagab_migrator', now(), 8, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (7, '42', 'super admin permanente', 'SQL', 'V42__super_admin_permanente.sql', 2029451841, 'sagab_migrator', now(), 16, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (8, '43', 'evaluaciones interactivas', 'SQL', 'V43__evaluaciones_interactivas.sql', -1543899067, 'sagab_migrator', now(), 42, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (9, '44', 'pensiones y conciliacion bancaria', 'SQL', 'V44__pensiones_y_conciliacion_bancaria.sql', -887372070, 'sagab_migrator', now(), 50, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (10, '45', 'aulas virtuales y recordatorios', 'SQL', 'V45__aulas_virtuales_y_recordatorios.sql', -1704312049, 'sagab_migrator', now(), 26, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (11, '46', 'automatizaciones recuperables y zona auditoria', 'SQL', 'V46__automatizaciones_recuperables_y_zona_auditoria.sql', 854380639, 'sagab_migrator', now(), 20, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (12, '47', 'trabajos financieros persistidos', 'SQL', 'V47__trabajos_financieros_persistidos.sql', -1950790723, 'sagab_migrator', now(), 5, true);
INSERT INTO sagab.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) VALUES (13, '48', 'requisitos crud identidad origen y checks', 'SQL', 'V48__requisitos_crud_identidad_origen_y_checks.sql', 1432188522, 'sagab_migrator', now(), 168, true);

INSERT INTO sagab.materia (id_materia, codigo, nombre, area) OVERRIDING SYSTEM VALUE VALUES (1, 'MAT', 'Matemáticas', 'Ciencias Exactas');
INSERT INTO sagab.materia (id_materia, codigo, nombre, area) OVERRIDING SYSTEM VALUE VALUES (2, 'LEN', 'Lengua y Literatura', 'Lengua');
INSERT INTO sagab.materia (id_materia, codigo, nombre, area) OVERRIDING SYSTEM VALUE VALUES (3, 'CCNN', 'Ciencias Naturales', 'Ciencias');
INSERT INTO sagab.materia (id_materia, codigo, nombre, area) OVERRIDING SYSTEM VALUE VALUES (4, 'HIS', 'Historia', 'Sociales');
INSERT INTO sagab.materia (id_materia, codigo, nombre, area) OVERRIDING SYSTEM VALUE VALUES (5, 'ING', 'Inglés', 'Idiomas');

INSERT INTO sagab.paralelo (id_paralelo, nivel, seccion, anio_lectivo, aforo_maximo) OVERRIDING SYSTEM VALUE VALUES (1, '1° BGU', 'A', '2025-2026', 35);
INSERT INTO sagab.paralelo (id_paralelo, nivel, seccion, anio_lectivo, aforo_maximo) OVERRIDING SYSTEM VALUE VALUES (2, '1° BGU', 'B', '2025-2026', 35);
INSERT INTO sagab.paralelo (id_paralelo, nivel, seccion, anio_lectivo, aforo_maximo) OVERRIDING SYSTEM VALUE VALUES (3, '2° BGU', 'A', '2025-2026', 35);
INSERT INTO sagab.paralelo (id_paralelo, nivel, seccion, anio_lectivo, aforo_maximo) OVERRIDING SYSTEM VALUE VALUES (4, '2° BGU', 'B', '2025-2026', 35);
INSERT INTO sagab.paralelo (id_paralelo, nivel, seccion, anio_lectivo, aforo_maximo) OVERRIDING SYSTEM VALUE VALUES (5, '3° BGU', 'A', '2025-2026', 35);
INSERT INTO sagab.paralelo (id_paralelo, nivel, seccion, anio_lectivo, aforo_maximo) OVERRIDING SYSTEM VALUE VALUES (6, '3° BGU', 'B', '2025-2026', 35);

INSERT INTO sagab.periodo_academico (id_periodo, nombre, anio_lectivo, fecha_inicio, fecha_fin, activo) OVERRIDING SYSTEM VALUE VALUES (1, 'Período académico', '2025-2026', '2025-09-01', '2026-07-31', true);

INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (1, 'CALIFICACION_LEER', 'ACADEMICO', 'Consultar calificaciones');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (2, 'CALIFICACION_ESCRIBIR', 'ACADEMICO', 'Registrar/editar calificaciones propias');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (3, 'CALIFICACION_ELIMINAR', 'ACADEMICO', 'Eliminar calificaciones');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (4, 'ASISTENCIA_LEER', 'ASISTENCIA', 'Consultar asistencia');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (5, 'ASISTENCIA_ESCRIBIR', 'ASISTENCIA', 'Registrar asistencia');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (6, 'ASISTENCIA_ELIMINAR', 'ASISTENCIA', 'Eliminar registros de asistencia');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (7, 'DISCIPLINA_LEER', 'DISCIPLINA', 'Consultar incidencias');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (8, 'DISCIPLINA_ESCRIBIR', 'DISCIPLINA', 'Registrar incidencias y actas');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (9, 'DISCIPLINA_ELIMINAR', 'DISCIPLINA', 'Eliminar incidencias');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (10, 'FINANZAS_LEER', 'FINANCIERO', 'Consultar estados de cuenta');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (11, 'FINANZAS_ESCRIBIR', 'FINANCIERO', 'Registrar pagos y rubros');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (12, 'FINANZAS_ELIMINAR', 'FINANCIERO', 'Anular obligaciones/pagos');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (13, 'MENSAJERIA_TOTAL', 'MENSAJERIA', 'Enviar a cualquier actor y circulares');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (14, 'MENSAJERIA_LIMITADA', 'MENSAJERIA', 'Enviar/recibir con docentes y dirección');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (15, 'CONFIG_TOTAL', 'CONFIG', 'Períodos, paralelos, materias, parámetros');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (16, 'USUARIOS_TOTAL', 'CONFIG', 'Gestión de usuarios y roles');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (17, 'AUDITORIA_LEER', 'AUDITORIA', 'Consultar bitácora de auditoría');
INSERT INTO sagab.permiso (id_permiso, codigo, modulo, descripcion) OVERRIDING SYSTEM VALUE VALUES (18, 'REPORTES_EXPORTAR', 'ACADEMICO', 'Exportar reportes PDF/Excel');

INSERT INTO sagab.rol (id_rol, codigo, nombre, descripcion, creado_en) OVERRIDING SYSTEM VALUE VALUES (1, 'ADMIN', 'Administrador', 'Acceso total: configuración, usuarios y todos los módulos', '2026-12-12 03:03:34.519593+00');
INSERT INTO sagab.rol (id_rol, codigo, nombre, descripcion, creado_en) OVERRIDING SYSTEM VALUE VALUES (2, 'DOCENTE', 'Docente de Aula', 'Registra calificaciones, asistencia e incidencias de sus paralelos', '2026-12-12 03:03:34.519593+00');
INSERT INTO sagab.rol (id_rol, codigo, nombre, descripcion, creado_en) OVERRIDING SYSTEM VALUE VALUES (3, 'REPRESENTANTE', 'Representante Legal', 'Consulta información de sus representados y mensajería limitada', '2026-12-12 03:03:34.519593+00');
INSERT INTO sagab.rol (id_rol, codigo, nombre, descripcion, creado_en) OVERRIDING SYSTEM VALUE VALUES (4, 'AUDITOR', 'Auditor', 'Solo lectura de la bitácora de auditoría y eventos de seguridad', '2026-12-12 03:03:34.519593+00');
INSERT INTO sagab.rol (id_rol, codigo, nombre, descripcion, creado_en) OVERRIDING SYSTEM VALUE VALUES (5, 'DECE', 'Consejería DECE', 'Gestión y seguimiento de incidencias disciplinarias', '2026-12-12 03:03:34.519593+00');
INSERT INTO sagab.rol (id_rol, codigo, nombre, descripcion, creado_en) OVERRIDING SYSTEM VALUE VALUES (6, 'ESTUDIANTE', 'Estudiante', 'Consulta sus propias calificaciones, asistencia y mensajería (Portal Familiar)', '2026-12-12 03:03:34.56471+00');
INSERT INTO sagab.rol (id_rol, codigo, nombre, descripcion, creado_en) OVERRIDING SYSTEM VALUE VALUES (8, 'SUPER_ADMIN', 'Superadministrador', 'Funciones de Secretaría y gestión exclusiva de cuentas del sistema', '2026-12-12 03:03:35.09514+00');

INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 1);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (2, 1);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (3, 1);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 2);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (2, 2);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 3);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 4);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (2, 4);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (3, 4);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (5, 4);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 5);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (2, 5);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 6);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 7);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (2, 7);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (3, 7);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (5, 7);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 8);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (2, 8);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (5, 8);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 9);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 10);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (3, 10);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 11);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 12);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 13);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (2, 13);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (5, 13);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 14);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (3, 14);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 15);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 16);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 17);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (4, 17);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (1, 18);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (2, 18);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (6, 1);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (6, 4);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (6, 14);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 1);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 2);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 3);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 4);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 5);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 6);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 7);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 8);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 9);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 10);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 11);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 12);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 13);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 14);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 15);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 16);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 17);
INSERT INTO sagab.rol_permiso (id_rol, id_permiso) VALUES (8, 18);

INSERT INTO sagab.rubro (id_rubro, tipo, nombre, valor, anio_lectivo) OVERRIDING SYSTEM VALUE VALUES (1, 'MATRICULA', 'Matrícula', 250.00, '2025-2026');
INSERT INTO sagab.rubro (id_rubro, tipo, nombre, valor, anio_lectivo) OVERRIDING SYSTEM VALUE VALUES (2, 'PENSION', 'Mensualidad', 180.00, '2025-2026');
INSERT INTO sagab.rubro (id_rubro, tipo, nombre, valor, anio_lectivo) OVERRIDING SYSTEM VALUE VALUES (3, 'OTRO', 'Uniforme', 45.00, '2025-2026');
INSERT INTO sagab.rubro (id_rubro, tipo, nombre, valor, anio_lectivo) OVERRIDING SYSTEM VALUE VALUES (4, 'OTRO', 'Otro (especifique)', 0.00, '2025-2026');

-- ───────────────────────────────────────────────────────────────────────────
-- DATOS DE SEMILLA (100 % ficticios; correos @example.com)
--
-- Todas las cuentas nacen INACTIVAS y con una contraseña imposible de usar.
-- Ver la cabecera del archivo para activar la cuenta de administración.
--
-- Dos tablas son catálogos cerrados por un CHECK y no admiten cinco filas:
-- auditoria.politica_retencion (3 categorías) y
-- sagab.fin_preferencia_notificacion (4 roles). Se cargan completas.
-- ───────────────────────────────────────────────────────────────────────────
SET search_path = sagab, public;

-- Catálogos que las migraciones dejan con menos de cinco filas
INSERT INTO sagab.periodo_academico (id_periodo, nombre, anio_lectivo, fecha_inicio, fecha_fin, activo)
OVERRIDING SYSTEM VALUE VALUES
  (101, 'Período académico', '2021-2022', '2021-09-01', '2022-07-31', false),
  (102, 'Período académico', '2022-2023', '2022-09-01', '2023-07-31', false),
  (103, 'Período académico', '2023-2024', '2023-09-01', '2024-07-31', false),
  (104, 'Período académico', '2024-2025', '2024-09-01', '2025-07-31', false);

INSERT INTO sagab.rubro (id_rubro, tipo, nombre, valor, anio_lectivo) OVERRIDING SYSTEM VALUE VALUES
  (101, 'EXTRACURRICULAR', 'Club de robótica', 35.00, '2025-2026');

-- Usuarios: 101 administración, 102-106 docentes, 107-111 representantes,
-- 112-116 estudiantes, 117 consejería DECE, 118 auditoría
INSERT INTO sagab.usuario (id_usuario, email, username, hash_password, nombres, apellidos, cedula, telefono, estado)
OVERRIDING SYSTEM VALUE VALUES
  (101, 'admin@example.com',          'seed.admin',   '!sin-clave', 'Admin',    'Demostración', NULL, NULL, 'INACTIVO'),
  (102, 'docente1@example.com',       'seed.docente1','!sin-clave', 'Docente',  'Ficticio Uno',    NULL, '0990000102', 'INACTIVO'),
  (103, 'docente2@example.com',       'seed.docente2','!sin-clave', 'Docente',  'Ficticio Dos',    NULL, '0990000103', 'INACTIVO'),
  (104, 'docente3@example.com',       'seed.docente3','!sin-clave', 'Docente',  'Ficticio Tres',   NULL, '0990000104', 'INACTIVO'),
  (105, 'docente4@example.com',       'seed.docente4','!sin-clave', 'Docente',  'Ficticio Cuatro', NULL, '0990000105', 'INACTIVO'),
  (106, 'docente5@example.com',       'seed.docente5','!sin-clave', 'Docente',  'Ficticio Cinco',  NULL, '0990000106', 'INACTIVO'),
  (107, 'representante1@example.com', 'seed.rep1',    '!sin-clave', 'Representante', 'Prueba Uno',    NULL, '0990000107', 'INACTIVO'),
  (108, 'representante2@example.com', 'seed.rep2',    '!sin-clave', 'Representante', 'Prueba Dos',    NULL, '0990000108', 'INACTIVO'),
  (109, 'representante3@example.com', 'seed.rep3',    '!sin-clave', 'Representante', 'Prueba Tres',   NULL, '0990000109', 'INACTIVO'),
  (110, 'representante4@example.com', 'seed.rep4',    '!sin-clave', 'Representante', 'Prueba Cuatro', NULL, '0990000110', 'INACTIVO'),
  (111, 'representante5@example.com', 'seed.rep5',    '!sin-clave', 'Representante', 'Prueba Cinco',  NULL, '0990000111', 'INACTIVO'),
  (112, 'estudiante1@example.com',    'seed.est1',    '!sin-clave', 'Alfa Beta',   'Prueba Uno',    NULL, NULL, 'INACTIVO'),
  (113, 'estudiante2@example.com',    'seed.est2',    '!sin-clave', 'Gama Delta',  'Prueba Dos',    NULL, NULL, 'INACTIVO'),
  (114, 'estudiante3@example.com',    'seed.est3',    '!sin-clave', 'Sigma Omega', 'Prueba Tres',   NULL, NULL, 'INACTIVO'),
  (115, 'estudiante4@example.com',    'seed.est4',    '!sin-clave', 'Kappa Lambda','Prueba Cuatro', NULL, NULL, 'INACTIVO'),
  (116, 'estudiante5@example.com',    'seed.est5',    '!sin-clave', 'Delta Sigma', 'Prueba Cinco',  NULL, NULL, 'INACTIVO'),
  (117, 'dece@example.com',           'seed.dece',    '!sin-clave', 'Consejería',  'Demostración',  NULL, NULL, 'INACTIVO'),
  (118, 'auditor@example.com',        'seed.auditor', '!sin-clave', 'Auditoría',   'Demostración',  NULL, NULL, 'INACTIVO');

INSERT INTO sagab.usuario_rol (id_usuario, id_rol)
SELECT u.id_usuario, r.id_rol FROM sagab.usuario u JOIN sagab.rol r ON r.codigo = CASE
  WHEN u.id_usuario = 101 THEN 'ADMIN'
  WHEN u.id_usuario BETWEEN 102 AND 106 THEN 'DOCENTE'
  WHEN u.id_usuario BETWEEN 107 AND 111 THEN 'REPRESENTANTE'
  WHEN u.id_usuario BETWEEN 112 AND 116 THEN 'ESTUDIANTE'
  WHEN u.id_usuario = 117 THEN 'DECE'
  ELSE 'AUDITOR' END
WHERE u.id_usuario BETWEEN 101 AND 118;

INSERT INTO sagab.docente (id_docente, id_usuario, titulo, fecha_ingreso) OVERRIDING SYSTEM VALUE
SELECT 100 + n, 101 + n, 'Licenciatura en Educación', DATE '2024-09-01' FROM generate_series(1, 5) n;

INSERT INTO sagab.representante (id_representante, id_usuario, parentesco, direccion) OVERRIDING SYSTEM VALUE
SELECT 100 + n, 106 + n, CASE WHEN n % 2 = 0 THEN 'Padre' ELSE 'Madre' END, 'Calle Ficticia ' || n
FROM generate_series(1, 5) n;

INSERT INTO sagab.estudiante (id_estudiante, codigo, cedula, nombres, apellidos, fecha_nacimiento, genero,
  id_paralelo, id_representante, id_usuario, telefono, tipo_sangre, direccion, contacto_emergencia,
  representante_nombres, representante_apellidos, representante_cedula, parentesco,
  representante_email, representante_telefono, origen)
OVERRIDING SYSTEM VALUE VALUES
  (101, 'EST-100001', '1700000019', 'Alfa Beta', 'Prueba Uno', '2009-01-15', 'F', (SELECT id_paralelo FROM sagab.paralelo WHERE nivel = '1° BGU' AND seccion = 'A' AND anio_lectivo = '2025-2026'), 101, 112, '0990000201', 'O+', 'Calle Ficticia 1', 'Contacto Demo 0990000101', 'Representante', 'Prueba Uno', '0900000019', 'Madre', 'representante1@example.com', '0990000101', 'SAGAB'),
  (102, 'EST-100002', '1700000027', 'Gama Delta', 'Prueba Dos', '2010-02-15', 'M', (SELECT id_paralelo FROM sagab.paralelo WHERE nivel = '1° BGU' AND seccion = 'A' AND anio_lectivo = '2025-2026'), 102, 113, '0990000202', 'O+', 'Calle Ficticia 2', 'Contacto Demo 0990000102', 'Representante', 'Prueba Dos', '0900000027', 'Padre', 'representante2@example.com', '0990000102', 'SAGAB'),
  (103, 'EST-100003', '1700000035', 'Sigma Omega', 'Prueba Tres', '2009-03-15', 'F', (SELECT id_paralelo FROM sagab.paralelo WHERE nivel = '1° BGU' AND seccion = 'A' AND anio_lectivo = '2025-2026'), 103, 114, '0990000203', 'O+', 'Calle Ficticia 3', 'Contacto Demo 0990000103', 'Representante', 'Prueba Tres', '0900000035', 'Madre', 'representante3@example.com', '0990000103', 'CSV'),
  (104, 'EST-100004', '1700000043', 'Kappa Lambda', 'Prueba Cuatro', '2010-04-15', 'M', (SELECT id_paralelo FROM sagab.paralelo WHERE nivel = '1° BGU' AND seccion = 'A' AND anio_lectivo = '2025-2026'), 104, 115, '0990000204', 'O+', 'Calle Ficticia 4', 'Contacto Demo 0990000104', 'Representante', 'Prueba Cuatro', '0900000043', 'Padre', 'representante4@example.com', '0990000104', 'SOAP_EXTERNO'),
  (105, 'EST-100005', '1700000050', 'Delta Sigma', 'Prueba Cinco', '2009-05-15', 'F', (SELECT id_paralelo FROM sagab.paralelo WHERE nivel = '1° BGU' AND seccion = 'A' AND anio_lectivo = '2025-2026'), 105, 116, '0990000205', 'O+', 'Calle Ficticia 5', 'Contacto Demo 0990000105', 'Representante', 'Prueba Cinco', '0900000050', 'Madre', 'representante5@example.com', '0990000105', 'SOAP_EXTERNO');

INSERT INTO sagab.asignacion_docente (id_asignacion, id_docente, id_materia, id_paralelo, id_periodo)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n,
  (SELECT id_materia FROM sagab.materia ORDER BY id_materia OFFSET n - 1 LIMIT 1),
  (SELECT id_paralelo FROM sagab.paralelo WHERE nivel = '1° BGU' AND seccion = 'A' AND anio_lectivo = '2025-2026'),
  (SELECT id_periodo FROM sagab.periodo_academico WHERE activo)
FROM generate_series(1, 5) n;

INSERT INTO sagab.asistencia (id_asistencia, id_estudiante, id_paralelo, fecha, estado, justificacion, registrado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, e.id_paralelo, DATE '2025-10-06',
  (ARRAY['PRESENTE','PRESENTE','ATRASO','AUSENCIA_JUSTIFICADA','AUSENCIA_INJUSTIFICADA'])[n]::sagab.estado_asistencia,
  CASE WHEN n = 4 THEN 'Certificado ficticio' END, 102
FROM generate_series(1, 5) n JOIN sagab.estudiante e ON e.id_estudiante = 100 + n;

INSERT INTO sagab.calificacion (id_calificacion, id_estudiante, id_asignacion, parcial, nota_tarea, nota_clase, nota_examen, observacion, registrado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 101, 1, 7 + n * 0.4, 8, 6 + n * 0.5, 'Primer parcial', 102 FROM generate_series(1, 5) n;

INSERT INTO sagab.tarea (id_tarea, id_asignacion, titulo, descripcion, fecha_limite, creado_por, parcial, puntaje)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 101, 'Actividad ' || n, 'Actividad de demostración', TIMESTAMPTZ '2025-10-15 18:00-05' + n * INTERVAL '1 day', 102, 1, 10
FROM generate_series(1, 5) n;

INSERT INTO sagab.tarea_adjunto (id_adjunto, id_tarea, nombre, archivo_url, archivo_nombre_original, archivo_mime_type, archivo_tamano_bytes, creado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 'Guía ' || n, 'semilla/guia-' || n || '.pdf', 'guia-' || n || '.pdf', 'application/pdf', 1024, 102
FROM generate_series(1, 5) n;

INSERT INTO sagab.entrega_tarea (id_entrega, id_tarea, id_estudiante, estado, fecha_entrega, nota, revisado_por, fecha_revision)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 100 + n, 'REVISADO', TIMESTAMPTZ '2025-10-14 10:00-05', 7 + n * 0.5, 102, TIMESTAMPTZ '2025-10-16 09:00-05'
FROM generate_series(1, 5) n;

INSERT INTO sagab.solicitud_cambio_nota (id_solicitud, id_entrega, nota_actual, nota_solicitada, motivo, solicitado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 7 + n * 0.5, 7.0 + n * 0.5 + 0.25, 'Corrección de la suma de puntos', 102 FROM generate_series(1, 5) n;

INSERT INTO sagab.evaluacion (id_evaluacion, id_asignacion, id_tarea, titulo, instrucciones, parcial, apertura, cierre,
  duracion_minutos, intentos_maximos, publicacion_resultados, estado, preguntas, creado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 101, 100 + n, 'Evaluación ' || n, 'Responda con calma.', 1,
  TIMESTAMPTZ '2025-10-01 08:00-05', TIMESTAMPTZ '2025-10-30 18:00-05', 30, 1, 'MANUAL', 'PUBLICADA',
  '[{"id":"p1","tipo":"RESPUESTA_LARGA","enunciado":"Explique con sus palabras.","puntos":10,"obligatoria":true,"opciones":[],"columnaDerecha":[],"correctas":[],"sensibleMayusculas":false}]'::jsonb, 102
FROM generate_series(1, 5) n;

INSERT INTO sagab.evaluacion_participante (id_entrega, id_evaluacion, finalizado_en)
SELECT 100 + n, 100 + n, TIMESTAMPTZ '2025-10-14 10:00-05' FROM generate_series(1, 5) n;

INSERT INTO sagab.evaluacion_intento (id_intento, id_evaluacion, id_entrega, numero, solicitud, estado, iniciado_en, vence_en, entregado_en)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 100 + n, 1, gen_random_uuid(), 'CORREGIDO',
  TIMESTAMPTZ '2025-10-14 09:30-05', TIMESTAMPTZ '2025-10-14 10:00-05', TIMESTAMPTZ '2025-10-14 09:55-05'
FROM generate_series(1, 5) n;

INSERT INTO sagab.evaluacion_archivo (id_archivo, id_evaluacion, clave, nombre, mime, bytes, creado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 'semilla/evaluacion-' || n || '.png', 'figura-' || n || '.png', 'image/png', 512, 102 FROM generate_series(1, 5) n;

INSERT INTO sagab.evaluacion_job (tipo, id_recurso, estado, intentos)
SELECT 'INTENTO', 100 + n, 'RESUELTO', 1 FROM generate_series(1, 5) n;

INSERT INTO sagab.recordatorio_evaluacion (id, id_evaluacion, id_destinatario, tipo, estado, proximo_intento)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 111 + n, 'APERTURA', 'ENVIADO', TIMESTAMPTZ '2025-10-01 08:00-05' FROM generate_series(1, 5) n;

INSERT INTO sagab.recurso_academico (id_recurso, id_asignacion, tipo, nombre, url_externa, creado_por, semana, descripcion)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 101, 'LINK_CLASE', 'Recurso semana ' || n, 'https://example.com/recurso/' || n, 102, n, 'Material de apoyo'
FROM generate_series(1, 5) n;

INSERT INTO sagab.clase_virtual (id_clase, id_asignacion, titulo, inicio, fin, sala, creado_por) OVERRIDING SYSTEM VALUE
SELECT 100 + n, 101, 'Clase virtual ' || n,
  TIMESTAMPTZ '2025-10-06 10:00-05' + n * INTERVAL '1 day', TIMESTAMPTZ '2025-10-06 11:00-05' + n * INTERVAL '1 day',
  'sagab-semilla-' || n, 102
FROM generate_series(1, 5) n;

INSERT INTO sagab.ingreso_clase_virtual (id_ingreso, id_clase, id_usuario, solicitudes) OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 111 + n, 1 FROM generate_series(1, 5) n;

INSERT INTO sagab.recordatorio_clase_virtual (id_recordatorio, id_clase, id_destinatario, version_clase, estado, proximo_intento, enviado_en)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 111 + n, 0, 'ENVIADO', TIMESTAMPTZ '2025-10-06 09:00-05', TIMESTAMPTZ '2025-10-06 09:00-05'
FROM generate_series(1, 5) n;

INSERT INTO sagab.evento_calendario (id_evento, titulo, descripcion, inicio, fin, lugar, categoria, estado, creado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, (ARRAY['Reunión de padres','Feria de ciencias','Capacitación docente','Jornada deportiva','Casa abierta'])[n],
  'Evento de demostración', TIMESTAMPTZ '2025-11-03 09:00-05' + n * INTERVAL '1 day',
  TIMESTAMPTZ '2025-11-03 11:00-05' + n * INTERVAL '1 day', 'Auditorio',
  (ARRAY['REUNION','ACADEMICO','CAPACITACION','DEPORTIVO','CULTURAL'])[n], 'PUBLICADO', 101
FROM generate_series(1, 5) n;

INSERT INTO sagab.evento_calendario_adjunto (id_adjunto, id_evento, nombre, archivo_url, archivo_nombre_original, archivo_mime_type, archivo_tamano_bytes, creado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 'Agenda ' || n, 'semilla/agenda-' || n || '.pdf', 'agenda-' || n || '.pdf', 'application/pdf', 2048, 101
FROM generate_series(1, 5) n;

INSERT INTO sagab.mensaje (id_mensaje, id_remitente, asunto, cuerpo) OVERRIDING SYSTEM VALUE
SELECT 100 + n, CASE WHEN n <= 3 THEN 101 ELSE 117 END, 'Aviso ' || n, 'Mensaje de demostración.' FROM generate_series(1, 5) n;

INSERT INTO sagab.mensaje_destinatario (id_mensaje, id_destinatario)
SELECT 100 + n, 111 + n FROM generate_series(1, 5) n;

INSERT INTO sagab.notificacion (id_notificacion, id_destinatario, id_calificacion, materia, calificacion, mensaje, tipo)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 106 + n, 100 + n, 'Matemáticas', 8.50, 'Se publicó una calificación.', 'CALIFICACION' FROM generate_series(1, 5) n;

INSERT INTO sagab.seguimiento_dece (id_seguimiento, id_estudiante, registrado_por, fecha_inicio, estado, observacion)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 117, DATE '2025-10-01', 'ACTIVO', 'Seguimiento de demostración' FROM generate_series(1, 5) n;

INSERT INTO sagab.seguimiento_dece_historial (id_historial, id_seguimiento, estado_nuevo, observacion, cambiado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 'ACTIVO', 'Apertura del expediente', 117 FROM generate_series(1, 5) n;

INSERT INTO sagab.seguimiento_dece_mensaje (id_seguimiento_mensaje, id_seguimiento, id_mensaje, id_destinatario, enviado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 100 + n, 111 + n, 117 FROM generate_series(1, 5) n;

INSERT INTO sagab.incidencia_disciplinaria (id_incidencia, id_estudiante, gravedad, descripcion, fecha_incidente, registrado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 'LEVE', 'Atraso reiterado (ejemplo).', DATE '2025-10-02', 102 FROM generate_series(1, 5) n;

-- Finanzas
INSERT INTO sagab.fin_politica_pension (id, id_periodo, id_rubro, valor_base, mes_inicio, mes_fin, dia_vencimiento, creado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, p.id_periodo, r.id_rubro, 180.00, date_trunc('month', p.fecha_inicio)::date, date_trunc('month', p.fecha_fin)::date, 10, 101
FROM (SELECT *, row_number() OVER (ORDER BY anio_lectivo) AS n FROM sagab.periodo_academico) p
CROSS JOIN (SELECT id_rubro FROM sagab.rubro WHERE tipo = 'PENSION' LIMIT 1) r
WHERE p.n <= 5;

INSERT INTO sagab.fin_beneficio (id, id_politica, id_estudiante, categoria, tipo, valor, mes_inicio, mes_fin, autorizado_por)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 105, 100 + n, 'BECA', 'PORCENTAJE', 10, DATE '2025-09-01', DATE '2026-07-01', 101 FROM generate_series(1, 5) n;

INSERT INTO sagab.obligacion_pago (id_obligacion, id_estudiante, id_rubro, mes, valor, fecha_vencimiento, estado)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, (SELECT id_rubro FROM sagab.rubro WHERE tipo = 'PENSION' LIMIT 1),
  DATE '2025-10-01', 162.00, DATE '2025-10-10', CASE WHEN n <= 3 THEN 'PAGADO' ELSE 'PENDIENTE' END::sagab.estado_pago
FROM generate_series(1, 5) n;

INSERT INTO sagab.fin_importacion_bancaria (id, alias_cuenta, hash_archivo, importado_por) OVERRIDING SYSTEM VALUE
SELECT 100 + n, 'cuenta-demo', encode(sha256(convert_to('importacion-' || n, 'UTF8')), 'hex'), 101 FROM generate_series(1, 5) n;

INSERT INTO sagab.fin_movimiento_bancario (id, id_importacion, alias_cuenta, identificador, fecha, valor, moneda, referencia)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 'cuenta-demo', 'MOV-' || n, DATE '2025-10-05', 162.00, 'USD', 'REF-DEMO-' || n FROM generate_series(1, 5) n;

INSERT INTO sagab.pago (id_pago, id_obligacion, valor_pagado, metodo, numero_recibo, registrado_por, estado_revision)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, CASE WHEN n <= 3 THEN 162.00 ELSE 50.00 END, 'EFECTIVO', 'REC-SEM-' || n, 101, 'APROBADO'
FROM generate_series(1, 5) n;

INSERT INTO sagab.fin_analisis_comprobante (id_pago, estado)
SELECT 100 + n, 'NO_CONFIGURADO' FROM generate_series(1, 5) n;

INSERT INTO sagab.fin_transicion_pago (id, id_pago, estado_nuevo, responsable) OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, 'APROBADO', 101 FROM generate_series(1, 5) n;

INSERT INTO sagab.fin_trabajo (clave, tipo, id_politica, estado, intentos)
SELECT 'PENSION:' || (100 + n) || ':2025-10', 'PENSION', 100 + n, 'RESUELTO', 1 FROM generate_series(1, 5) n;

INSERT INTO sagab.fin_evento_notificacion (evento, id_destinatario)
SELECT 'SEMILLA:PAGO:' || n, 106 + n FROM generate_series(1, 5) n;

INSERT INTO sagab.fin_historial (tabla, id_registro, operacion, actor)
SELECT 'pago', 100 + n, 'INSERT', 'semilla' FROM generate_series(1, 5) n;

-- Seguridad: tokens ya revocados (no sirven para iniciar sesión)
INSERT INTO sagab.refresh_token (id_token, id_usuario, token_hash, expira_en, revocado) OVERRIDING SYSTEM VALUE
SELECT 100 + n, 100 + n, encode(sha256(convert_to('refresco-semilla-' || n, 'UTF8')), 'hex'), TIMESTAMPTZ '2025-09-02 00:00-05', true
FROM generate_series(1, 5) n;

INSERT INTO sagab.token_credencial (id_token, id_usuario, tipo, token_hash, expira_en, revocado_en, creado_en)
OVERRIDING SYSTEM VALUE
SELECT 100 + n, 101 + n, 'ACTIVACION', encode(sha256(convert_to('token-semilla-' || n, 'UTF8')), 'hex'),
  TIMESTAMPTZ '2025-09-02 00:00-05', TIMESTAMPTZ '2025-09-01 12:00-05', TIMESTAMPTZ '2025-09-01 00:00-05'
FROM generate_series(1, 5) n;

INSERT INTO auditoria.evento_seguridad (operacion, usuario_app, detalle)
SELECT (ARRAY['LOGIN','LOGOUT','LOGIN_FALLIDO','EXPORTACION','ACCESO_DENEGADO'])[n]::auditoria.tipo_operacion,
  'seed.admin', 'Evento de ejemplo ' || n
FROM generate_series(1, 5) n;

-- Las columnas IDENTITY continúan después del mayor id insertado.
DO $semilla$
DECLARE c record;
BEGIN
  FOR c IN
    SELECT format('%I.%I', table_schema, table_name) AS tabla, column_name
    FROM information_schema.columns
    WHERE table_schema = 'sagab' AND is_identity = 'YES'
  LOOP
    EXECUTE format('SELECT setval(pg_get_serial_sequence(%L, %L), GREATEST((SELECT COALESCE(max(%I), 0) FROM %s), 1))',
                   c.tabla, c.column_name, c.column_name, c.tabla);
  END LOOP;
END
$semilla$;
