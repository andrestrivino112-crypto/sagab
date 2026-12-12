-- ============================================================================
-- V48: llaves primarias IDENTITY, origen del registro y CHECK de formato.
-- Aditiva: no borra datos ni reescribe migraciones anteriores.
-- ============================================================================

-- 1. Toda PK autonumérica de `sagab` pasa a BIGINT GENERATED ALWAYS AS IDENTITY.
--    Las PK INTEGER/SMALLINT de catálogo se amplían junto con las FK que las referencian.
--    `auditoria` queda igual: su retención reinserta filas conservando el identificador.
DO $identidad$
DECLARE
    pk   RECORD;
    fk   RECORD;
    v_siguiente BIGINT;
BEGIN
    FOR pk IN
        SELECT c.oid AS tabla_oid, c.relname AS tabla, a.attname AS columna, a.attnum, a.atttypid,
               pg_get_serial_sequence(format('sagab.%I', c.relname), a.attname) AS secuencia
        FROM pg_index i
        JOIN pg_class c ON c.oid = i.indrelid
        JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = i.indkey[0]
        WHERE i.indisprimary AND i.indnkeyatts = 1
          AND c.relnamespace = 'sagab'::regnamespace
          AND a.attidentity = ''
          AND pg_get_serial_sequence(format('sagab.%I', c.relname), a.attname) IS NOT NULL
        ORDER BY c.relname
    LOOP
        IF pk.atttypid <> 'bigint'::regtype THEN
            EXECUTE format('ALTER TABLE sagab.%I ALTER COLUMN %I TYPE BIGINT', pk.tabla, pk.columna);
            FOR fk IN
                SELECT con.conrelid::regclass::text AS tabla_hija, a.attname AS columna_hija
                FROM pg_constraint con
                JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = con.conkey[1]
                WHERE con.contype = 'f' AND con.confrelid = pk.tabla_oid AND con.confkey[1] = pk.attnum
            LOOP
                EXECUTE format('ALTER TABLE %s ALTER COLUMN %I TYPE BIGINT', fk.tabla_hija, fk.columna_hija);
            END LOOP;
        END IF;

        EXECUTE format('SELECT coalesce(max(%I), 0) + 1 FROM sagab.%I', pk.columna, pk.tabla)
            INTO v_siguiente;
        EXECUTE format('ALTER TABLE sagab.%I ALTER COLUMN %I DROP DEFAULT', pk.tabla, pk.columna);
        EXECUTE format('DROP SEQUENCE %s', pk.secuencia);
        EXECUTE format('ALTER TABLE sagab.%I ALTER COLUMN %I ADD GENERATED ALWAYS AS IDENTITY (START WITH %s)',
                       pk.tabla, pk.columna, v_siguiente);
    END LOOP;
END
$identidad$;

-- 2. Origen del registro: pantalla interna, archivo CSV o sistema externo por SOAP.
ALTER TABLE sagab.estudiante
    ADD COLUMN origen VARCHAR(20) NOT NULL DEFAULT 'SAGAB',
    ADD CONSTRAINT estudiante_origen_check CHECK (origen IN ('SAGAB', 'CSV', 'SOAP_EXTERNO'));
COMMENT ON COLUMN sagab.estudiante.origen IS 'Canal por el que entró la matrícula.';

-- 3. Última barrera de validación. NOT VALID: no falla por datos históricos,
--    pero PostgreSQL exige la regla en todo INSERT y UPDATE desde ahora.
ALTER TABLE sagab.estudiante
    ADD CONSTRAINT estudiante_cedula_formato_check
        CHECK (cedula ~ '^[0-9]{10}$') NOT VALID,
    ADD CONSTRAINT estudiante_representante_cedula_check
        CHECK (representante_cedula IS NULL
               OR (representante_cedula ~ '^[0-9]{10}$' AND representante_cedula IS DISTINCT FROM cedula)) NOT VALID,
    ADD CONSTRAINT estudiante_telefono_check
        CHECK (telefono = '' OR telefono ~ '^(09[0-9]{8}|0[2-7][0-9]{7})$') NOT VALID,
    ADD CONSTRAINT estudiante_representante_telefono_check
        CHECK (representante_telefono ~ '^(09[0-9]{8}|0[2-7][0-9]{7})$') NOT VALID,
    ADD CONSTRAINT estudiante_representante_email_check
        CHECK (representante_email ~ '^[^@[:space:]]+@[^@[:space:]]+\.[^@[:space:]]+$') NOT VALID,
    ADD CONSTRAINT estudiante_tipo_sangre_check
        CHECK (tipo_sangre IN ('', 'A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-')) NOT VALID,
    ADD CONSTRAINT estudiante_fecha_nacimiento_check
        CHECK (fecha_nacimiento > DATE '1900-01-01') NOT VALID;

ALTER TABLE sagab.paralelo
    ADD CONSTRAINT paralelo_seccion_check CHECK (seccion ~ '^[A-Z]$') NOT VALID,
    ADD CONSTRAINT paralelo_anio_lectivo_check CHECK (anio_lectivo ~ '^[0-9]{4}-[0-9]{4}$') NOT VALID;

-- 4. Se validan las reglas contra las filas existentes. Si algún dato histórico no
--    cumple, esa restricción queda NOT VALID (sigue exigiéndose en filas nuevas) y el
--    simulacro de restauración la reportará hasta que el dato se corrija.
DO $validar$
DECLARE
    r RECORD;
BEGIN
    FOR r IN
        SELECT conrelid::regclass::text AS tabla, conname
        FROM pg_constraint
        WHERE contype = 'c' AND NOT convalidated
          AND conrelid IN ('sagab.estudiante'::regclass, 'sagab.paralelo'::regclass)
    LOOP
        BEGIN
            EXECUTE format('ALTER TABLE %s VALIDATE CONSTRAINT %I', r.tabla, r.conname);
        EXCEPTION WHEN check_violation THEN
            RAISE WARNING 'Datos históricos incumplen % en %; queda sin validar.', r.conname, r.tabla;
        END;
    END LOOP;
END
$validar$;
