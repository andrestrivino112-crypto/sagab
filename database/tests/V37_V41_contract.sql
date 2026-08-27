\set ON_ERROR_STOP on

-- Contratos estructurales y de privilegios del rango V37-V41. Es de solo
-- lectura y puede ejecutarse en CI o sobre un restore aislado.
BEGIN TRANSACTION READ ONLY;

DO $contratos$
DECLARE
    v_columnas TEXT[];
    v_enum TEXT[];
    v_hash_length INTEGER;
    v_json JSONB;
    v_funciones_security_definer TEXT[] := ARRAY[
        'fn_auditar', 'fn_crear_particion_siguiente_mes',
        'fn_evaluar_retencion', 'fn_preparar_horizonte_particiones',
        'fn_preparar_particion_mes', 'fn_redactar_historico'
    ];
    v_tablas_auditadas TEXT[] := ARRAY[
        'asignacion_docente', 'asistencia', 'calificacion', 'docente',
        'entrega_tarea', 'estudiante', 'evento_calendario',
        'evento_calendario_adjunto', 'incidencia_disciplinaria', 'mensaje',
        'notificacion', 'obligacion_pago', 'pago', 'recurso_academico',
        'representante', 'rubro', 'seguimiento_dece',
        'seguimiento_dece_historial', 'seguimiento_dece_mensaje',
        'solicitud_cambio_nota', 'tarea', 'tarea_adjunto',
        'token_credencial', 'usuario', 'usuario_rol'
    ];
BEGIN
    SELECT array_agg(column_name ORDER BY ordinal_position)
      INTO v_columnas
      FROM information_schema.columns
     WHERE table_schema = 'sagab' AND table_name = 'token_credencial';
    IF v_columnas IS DISTINCT FROM ARRAY[
        'id_token', 'id_usuario', 'tipo', 'token_hash', 'expira_en',
        'usado_en', 'revocado_en', 'creado_por', 'destino_enmascarado',
        'envio_estado', 'intentos_envio', 'ultimo_error_en', 'creado_en'
    ]::TEXT[] THEN
        RAISE EXCEPTION 'Contrato V37: columnas token_credencial cambiaron: %', v_columnas;
    END IF;

    SELECT array_agg(e.enumlabel ORDER BY e.enumsortorder)
      INTO v_enum
      FROM pg_enum e
      JOIN pg_type t ON t.oid = e.enumtypid
      JOIN pg_namespace n ON n.oid = t.typnamespace
     WHERE n.nspname = 'sagab' AND t.typname = 'tipo_token_credencial';
    IF v_enum IS DISTINCT FROM ARRAY['ACTIVACION', 'RECUPERACION']::TEXT[] THEN
        RAISE EXCEPTION 'Contrato V37: enum de credenciales invalido: %', v_enum;
    END IF;

    SELECT character_maximum_length
      INTO v_hash_length
      FROM information_schema.columns
     WHERE table_schema = 'sagab' AND table_name = 'usuario'
       AND column_name = 'hash_password';
    IF v_hash_length IS DISTINCT FROM 255 THEN
        RAISE EXCEPTION 'Contrato V37: hash_password no es VARCHAR(255)';
    END IF;

    IF (SELECT data_type
          FROM information_schema.columns
         WHERE table_schema = 'sagab' AND table_name = 'token_credencial'
           AND column_name = 'token_hash') IS DISTINCT FROM 'character varying' THEN
        RAISE EXCEPTION 'Contrato V41: token_hash no es VARCHAR compatible con JPA';
    END IF;

    IF NOT EXISTS (
        SELECT 1
          FROM pg_index i
          JOIN pg_class idx ON idx.oid = i.indexrelid
          JOIN pg_class tab ON tab.oid = i.indrelid
          JOIN pg_namespace n ON n.oid = tab.relnamespace
         WHERE n.nspname = 'sagab' AND tab.relname = 'usuario'
           AND idx.relname = 'uq_usuario_username_lower'
           AND i.indisunique AND i.indisvalid
           AND pg_get_indexdef(i.indexrelid) ~* 'lower'
    ) THEN
        RAISE EXCEPTION 'Contrato V37: falta unicidad case-insensitive de username';
    END IF;

    IF EXISTS (
        SELECT 1 FROM pg_roles
        WHERE rolname IN ('sagab_owner', 'sagab_auditor', 'sagab_readonly', 'sagab_backup')
          AND (rolcanlogin OR rolsuper OR rolcreatedb OR rolcreaterole
               OR rolreplication OR rolbypassrls)
    ) OR NOT pg_has_role('sagab_migrator', 'sagab_owner', 'MEMBER') THEN
        RAISE EXCEPTION 'Contrato de roles NOLOGIN/membresia incumplido';
    END IF;

    IF pg_get_userbyid((SELECT nspowner FROM pg_namespace WHERE nspname = 'sagab'))
           <> 'sagab_owner'
       OR pg_get_userbyid((SELECT nspowner FROM pg_namespace WHERE nspname = 'auditoria'))
           <> 'sagab_owner' THEN
        RAISE EXCEPTION 'Los esquemas no pertenecen a sagab_owner';
    END IF;

    IF has_schema_privilege('sagab_readonly', 'sagab', 'USAGE')
       OR has_table_privilege('sagab_readonly', 'sagab.usuario', 'SELECT')
       OR has_table_privilege('sagab_readonly', 'sagab.token_credencial', 'SELECT') THEN
        RAISE EXCEPTION 'sagab_readonly aun puede leer datos directos';
    END IF;

    IF NOT has_table_privilege('sagab_app', 'sagab.token_credencial', 'SELECT')
       OR NOT has_table_privilege('sagab_app', 'sagab.token_credencial', 'INSERT')
       OR NOT has_table_privilege('sagab_app', 'sagab.token_credencial', 'UPDATE')
       OR has_table_privilege('sagab_app', 'sagab.token_credencial', 'DELETE') THEN
        RAISE EXCEPTION 'Privilegios de app sobre token_credencial no son minimos';
    END IF;

    IF EXISTS (
        SELECT 1
          FROM pg_proc p
          JOIN pg_namespace n ON n.oid = p.pronamespace
         WHERE n.nspname = 'auditoria'
           AND p.proname = ANY (v_funciones_security_definer)
           AND (NOT p.prosecdef OR pg_get_userbyid(p.proowner) <> 'sagab_owner')
    ) OR (
        SELECT count(*)
          FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
         WHERE n.nspname = 'auditoria'
           AND p.proname = ANY (v_funciones_security_definer)
    ) <> cardinality(v_funciones_security_definer) THEN
        RAISE EXCEPTION 'SECURITY DEFINER no pertenece íntegramente a sagab_owner';
    END IF;

    IF EXISTS (
        SELECT esperado
          FROM unnest(v_tablas_auditadas) esperado
         WHERE NOT EXISTS (
             SELECT 1
               FROM pg_trigger t
               JOIN pg_class c ON c.oid = t.tgrelid
               JOIN pg_namespace n ON n.oid = c.relnamespace
              WHERE n.nspname = 'sagab' AND c.relname = esperado
                AND NOT t.tgisinternal
                AND pg_get_triggerdef(t.oid) LIKE '%auditoria.fn_auditar%'
         )
    ) THEN
        RAISE EXCEPTION 'Falta al menos un trigger de auditoria obligatorio';
    END IF;

    v_json := auditoria.fn_minimizar_json(
        'usuario',
        '{"id_usuario":7,"estado":"ACTIVO","hash_password":"x","email":"x","secreto_futuro":"x"}'::JSONB
    );
    IF v_json IS DISTINCT FROM '{"id_usuario":7,"estado":"ACTIVO"}'::JSONB THEN
        RAISE EXCEPTION 'Allowlist usuario fallo: %', v_json;
    END IF;

    v_json := auditoria.fn_minimizar_json(
        'calificacion',
        '{"id_calificacion":9,"promedio":8.75,"observacion":"privada","secreto_futuro":"x"}'::JSONB
    );
    IF v_json IS DISTINCT FROM '{"id_calificacion":9,"promedio":8.75}'::JSONB THEN
        RAISE EXCEPTION 'Allowlist calificacion fallo: %', v_json;
    END IF;

    v_json := auditoria.fn_minimizar_json(
        'token_credencial',
        '{"id_token":11,"envio_estado":"ENVIADO","token_hash":"x","destino_enmascarado":"x"}'::JSONB
    );
    IF v_json IS DISTINCT FROM '{"id_token":11,"envio_estado":"ENVIADO"}'::JSONB THEN
        RAISE EXCEPTION 'Allowlist token fallo: %', v_json;
    END IF;

    IF auditoria.fn_minimizar_json('tabla_futura', '{"id":1,"secreto":"x"}'::JSONB)
           IS DISTINCT FROM '{}'::JSONB THEN
        RAISE EXCEPTION 'Una tabla futura se filtra por default en auditoria';
    END IF;

    IF pg_get_functiondef('sagab.fn_validar_suma_pagos()'::regprocedure)
           !~* 'FOR[[:space:]]+UPDATE' THEN
        RAISE EXCEPTION 'Contrato V38: falta lock FOR UPDATE por obligacion';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_indexes
        WHERE schemaname = 'sagab' AND tablename = 'pago'
          AND indexname = 'uq_pago_comprobante_hash_obligacion'
          AND indexdef ~* 'UNIQUE'
    ) THEN
        RAISE EXCEPTION 'Contrato V38: falta indice unico de comprobante';
    END IF;

    IF EXISTS (
        SELECT 1 FROM auditoria.politica_retencion
        WHERE habilitada OR NOT bloqueo_legal OR dias_retencion IS NOT NULL
    ) OR (SELECT count(*) FROM auditoria.politica_retencion) <> 3 THEN
        RAISE EXCEPTION 'V40 activo una politica destructiva por default';
    END IF;

    IF pg_get_functiondef('auditoria.fn_crear_particion_siguiente_mes()'::regprocedure)
           NOT LIKE '%fn_preparar_horizonte_particiones(3, 100000)%' THEN
        RAISE EXCEPTION 'Scheduler V40 no prepara current..+3';
    END IF;

    IF EXISTS (
        SELECT 1 FROM sagab.usuario
        WHERE estado = 'ACTIVO'
          AND hash_password IN (
              '$2y$12$buFQn5mDzx2s8ZTx/ziMbeTyHqziZla9Wl7.mO838O//3DiPRkF6S',
              '$2y$12$8N7AHG7GJfWsh9SgPX5BROOUru935yAd5fon2cgBYjPh9AcB7CSL.'
          )
    ) THEN
        RAISE EXCEPTION 'Una semilla SUPER_ADMIN exacta sigue activa';
    END IF;
END
$contratos$;

SELECT 'Contratos V37-V41 verificados' AS resultado;
ROLLBACK;
