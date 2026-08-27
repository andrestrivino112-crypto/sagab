-- SAGAB V38 - invariantes financieras seguras bajo concurrencia.

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:migracion:38_integridad_financiera_concurrente', 0)
);

DO $rol_migracion$
BEGIN
    IF session_user <> 'sagab_migrator'
       OR NOT pg_has_role(session_user, 'sagab_owner', 'MEMBER') THEN
        RAISE EXCEPTION
            'V38 debe ejecutarse como sagab_migrator provisionado';
    END IF;
END
$rol_migracion$;

SET LOCAL ROLE sagab_owner;

DO $preflight$
BEGIN
    IF to_regclass('sagab.pago') IS NULL
       OR to_regclass('sagab.obligacion_pago') IS NULL
       OR to_regprocedure('sagab.fn_validar_suma_pagos()') IS NULL THEN
        RAISE EXCEPTION
            'No se puede aplicar V38: faltan componentes financieros de SAGAB v36.';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.pago
        WHERE comprobante_hash IS NOT NULL
        GROUP BY id_obligacion, comprobante_hash
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION
            'No se puede aplicar V38: hay comprobantes duplicados que requieren conciliacion manual.';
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
            'No se puede aplicar V38: existen obligaciones sobrepagadas que requieren conciliacion manual.';
    END IF;
END
$preflight$;

-- El chequeo previo permite sustituir el indice no unico sin perder datos.
DROP INDEX IF EXISTS sagab.idx_pago_comprobante_hash;
CREATE UNIQUE INDEX uq_pago_comprobante_hash_obligacion
    ON sagab.pago (id_obligacion, comprobante_hash)
    WHERE comprobante_hash IS NOT NULL;

-- Bloquear primero la obligacion serializa todos los INSERT/UPDATE aprobados
-- de una misma deuda. Tras esperar el lock, la segunda transaccion observa lo
-- confirmado por la primera y ya no puede aprobar un sobrepago.
CREATE OR REPLACE FUNCTION sagab.fn_validar_suma_pagos()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, sagab
AS $funcion$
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
$funcion$;

COMMENT ON FUNCTION sagab.fn_validar_suma_pagos() IS
    'Serializa por obligacion y evita sobrepago aun con aprobaciones concurrentes.';
