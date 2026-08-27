\set ON_ERROR_STOP on

BEGIN TRANSACTION READ ONLY;

DO $verificacion$
DECLARE
    v_v39 TIMESTAMPTZ;
    v_mes DATE;
    v_nombre TEXT;
    v_offset INTEGER;
BEGIN
    IF to_regclass('sagab.flyway_schema_history') IS NULL
       OR NOT EXISTS (
           SELECT 1 FROM sagab.flyway_schema_history
           WHERE version = '42' AND success
       ) THEN
        RAISE EXCEPTION 'Restore invalido: falta historial Flyway exitoso hasta V42';
    END IF;

    IF EXISTS (SELECT 1 FROM sagab.flyway_schema_history WHERE NOT success) THEN
        RAISE EXCEPTION 'Restore invalido: el historial Flyway contiene fallos';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM pg_constraint c
        JOIN pg_class t ON t.oid = c.conrelid
        JOIN pg_namespace n ON n.oid = t.relnamespace
        WHERE n.nspname IN ('sagab', 'auditoria')
          AND NOT c.convalidated
    ) THEN
        RAISE EXCEPTION 'Restore invalido: existen constraints no validados';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM pg_trigger t
        JOIN pg_class c ON c.oid = t.tgrelid
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname IN ('sagab', 'auditoria')
          AND NOT t.tgisinternal
          AND t.tgenabled <> 'O'
    ) THEN
        RAISE EXCEPTION 'Restore invalido: hay triggers de usuario deshabilitados';
    END IF;

    IF EXISTS (
        SELECT 1 FROM sagab.usuario
        WHERE username IS NOT NULL
        GROUP BY lower(username) HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Restore invalido: usernames equivalentes por mayusculas';
    END IF;

    IF EXISTS (
        SELECT 1 FROM sagab.pago
        WHERE comprobante_hash IS NOT NULL
        GROUP BY id_obligacion, comprobante_hash HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Restore invalido: comprobantes duplicados';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.obligacion_pago o
        JOIN (
            SELECT id_obligacion, sum(valor_pagado) total
            FROM sagab.pago
            WHERE estado_revision = 'APROBADO'
            GROUP BY id_obligacion
        ) p ON p.id_obligacion = o.id_obligacion
        WHERE p.total > o.valor
    ) THEN
        RAISE EXCEPTION 'Restore invalido: obligacion sobrepagada';
    END IF;

    IF EXISTS (
        SELECT 1 FROM pg_roles
        WHERE rolname IN ('sagab_owner', 'sagab_auditor', 'sagab_readonly', 'sagab_backup')
          AND rolcanlogin
    ) THEN
        RAISE EXCEPTION 'Restore invalido: un rol auxiliar conserva LOGIN';
    END IF;

    IF pg_get_userbyid((SELECT nspowner FROM pg_namespace WHERE nspname = 'sagab'))
           <> 'sagab_owner'
       OR pg_get_userbyid((SELECT nspowner FROM pg_namespace WHERE nspname = 'auditoria'))
           <> 'sagab_owner'
       OR has_schema_privilege('sagab_readonly', 'sagab', 'USAGE')
       OR has_table_privilege('sagab_readonly', 'sagab.usuario', 'SELECT') THEN
        RAISE EXCEPTION 'Restore invalido: propiedad o privilegios sanitizados incorrectos';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM sagab.usuario u
        JOIN sagab.usuario_rol ur ON ur.id_usuario = u.id_usuario
        JOIN sagab.rol r ON r.id_rol = ur.id_rol
        WHERE r.codigo = 'SUPER_ADMIN'
          AND u.estado = 'ACTIVO'
          AND u.eliminada_en IS NULL
    ) THEN
        RAISE EXCEPTION 'Restore invalido: no existe SUPER_ADMIN utilizable';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.usuario
        WHERE estado = 'ACTIVO'
          AND hash_password IN (
              '$2y$12$buFQn5mDzx2s8ZTx/ziMbeTyHqziZla9Wl7.mO838O//3DiPRkF6S',
              '$2y$12$8N7AHG7GJfWsh9SgPX5BROOUru935yAd5fon2cgBYjPh9AcB7CSL.'
          )
    ) THEN
        RAISE EXCEPTION 'Restore invalido: una credencial SUPER_ADMIN heredada sigue activa';
    END IF;

    SELECT installed_on
      INTO v_v39
      FROM sagab.flyway_schema_history
     WHERE version = '39' AND success
     ORDER BY installed_rank DESC
     LIMIT 1;

    IF EXISTS (
        SELECT 1
        FROM auditoria.registro_cambio r
        WHERE r.ejecutado_en >= v_v39
          AND (
              COALESCE(r.datos_antes, '{}'::JSONB) ?| ARRAY[
                  'hash_password','token_hash','cedula','representante_cedula',
                  'telefono','email','direccion','condicion_medica','contacto_emergencia'
              ]
           OR COALESCE(r.datos_despues, '{}'::JSONB) ?| ARRAY[
                  'hash_password','token_hash','cedula','representante_cedula',
                  'telefono','email','direccion','condicion_medica','contacto_emergencia'
              ]
          )
    ) THEN
        RAISE EXCEPTION 'Restore invalido: V39 dejo PII prohibida en auditoria nueva';
    END IF;

    FOR v_offset IN 0..3 LOOP
        v_mes := (date_trunc('month', now()) + make_interval(months => v_offset))::DATE;
        v_nombre := 'auditoria.registro_cambio_' || to_char(v_mes, 'YYYY_MM');
        IF to_regclass(v_nombre) IS NULL THEN
            RAISE EXCEPTION 'Restore invalido: falta particion %', v_nombre;
        END IF;
    END LOOP;

    IF EXISTS (
        SELECT 1
        FROM auditoria.registro_cambio_default
        WHERE ejecutado_en < date_trunc('month', now()) + INTERVAL '4 months'
    ) THEN
        RAISE EXCEPTION 'Restore invalido: DEFAULT contiene filas de meses que deben estar particionados';
    END IF;
END
$verificacion$;

SELECT auditoria.fn_evaluar_retencion();
SELECT 'Restore SAGAB verificado correctamente' AS resultado;
COMMIT;
