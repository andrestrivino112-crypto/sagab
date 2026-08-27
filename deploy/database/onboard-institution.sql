\set ON_ERROR_STOP on

-- Onboarding transaccional y parametrizado de UNA instalacion dedicada.
-- Variables psql requeridas:
--   period_name, academic_year, start_date, end_date
--   parallels_json: [{"nivel":"...","seccion":"A","aforo_maximo":35}]
--   subjects_json:  [{"codigo":"...","nombre":"...","area":"..."}]
--   fees_json:      [{"tipo":"PENSION","nombre":"...","valor":0.00}]
-- No se incluyen nombres institucionales ni montos predeterminados.

BEGIN;
SELECT pg_advisory_xact_lock(hashtextextended('sagab:onboarding:institucion', 0));

CREATE TEMP TABLE onboarding_config ON COMMIT DROP AS
SELECT btrim(:'period_name'::TEXT) AS period_name,
       btrim(:'academic_year'::TEXT) AS academic_year,
       :'start_date'::DATE AS start_date,
       :'end_date'::DATE AS end_date;

CREATE TEMP TABLE onboarding_parallels ON COMMIT DROP AS
SELECT btrim(nivel) AS nivel,
       upper(btrim(seccion)) AS seccion,
       aforo_maximo
  FROM jsonb_to_recordset(:'parallels_json'::JSONB)
       AS x(nivel TEXT, seccion TEXT, aforo_maximo INTEGER);

CREATE TEMP TABLE onboarding_subjects ON COMMIT DROP AS
SELECT upper(btrim(codigo)) AS codigo,
       btrim(nombre) AS nombre,
       NULLIF(btrim(area), '') AS area
  FROM jsonb_to_recordset(:'subjects_json'::JSONB)
       AS x(codigo TEXT, nombre TEXT, area TEXT);

CREATE TEMP TABLE onboarding_fees ON COMMIT DROP AS
SELECT upper(btrim(tipo)) AS tipo,
       btrim(nombre) AS nombre,
       valor
  FROM jsonb_to_recordset(:'fees_json'::JSONB)
       AS x(tipo TEXT, nombre TEXT, valor NUMERIC(8,2));

DO $validacion$
DECLARE
    v onboarding_config%ROWTYPE;
BEGIN
    IF to_regclass('sagab.periodo_academico') IS NULL
       OR to_regclass('sagab.paralelo') IS NULL
       OR to_regclass('sagab.materia') IS NULL
       OR to_regclass('sagab.rubro') IS NULL THEN
        RAISE EXCEPTION 'La estructura academica SAGAB no esta instalada';
    END IF;

    SELECT * INTO STRICT v FROM onboarding_config;
    IF v.period_name = '' OR length(v.period_name) > 60 THEN
        RAISE EXCEPTION 'Nombre de periodo invalido';
    END IF;
    IF v.academic_year !~ '^[0-9]{4}-[0-9]{4}$' THEN
        RAISE EXCEPTION 'academic_year debe usar YYYY-YYYY';
    END IF;
    IF substring(v.academic_year, 6, 4)::INTEGER
       <> substring(v.academic_year, 1, 4)::INTEGER + 1 THEN
        RAISE EXCEPTION 'Los años de academic_year deben ser consecutivos';
    END IF;
    IF v.end_date <= v.start_date THEN
        RAISE EXCEPTION 'end_date debe ser posterior a start_date';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM onboarding_parallels)
       OR NOT EXISTS (SELECT 1 FROM onboarding_subjects)
       OR NOT EXISTS (SELECT 1 FROM onboarding_fees) THEN
        RAISE EXCEPTION 'Paralelos, materias y rubros deben contener al menos una fila';
    END IF;

    IF EXISTS (
        SELECT 1 FROM onboarding_parallels
        WHERE nivel = '' OR length(nivel) > 30
           OR seccion !~ '^[A-Z]$'
           OR aforo_maximo NOT BETWEEN 1 AND 45
    ) OR EXISTS (
        SELECT 1 FROM onboarding_parallels
        GROUP BY nivel, seccion HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Catalogo de paralelos invalido o duplicado';
    END IF;

    IF EXISTS (
        SELECT 1 FROM onboarding_subjects
        WHERE codigo = '' OR length(codigo) > 15
           OR nombre = '' OR length(nombre) > 80
           OR length(COALESCE(area, '')) > 60
    ) OR EXISTS (
        SELECT 1 FROM onboarding_subjects
        GROUP BY codigo HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Catalogo de materias invalido o duplicado';
    END IF;

    IF EXISTS (
        SELECT 1 FROM onboarding_fees
        WHERE tipo NOT IN ('MATRICULA', 'PENSION', 'EXTRACURRICULAR', 'OTRO')
           OR nombre = '' OR length(nombre) > 80
           OR valor < 0 OR valor > 999999.99
    ) OR EXISTS (
        SELECT 1 FROM onboarding_fees
        GROUP BY lower(nombre) HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Catalogo de rubros invalido o duplicado';
    END IF;

    -- Un objeto existente con el mismo identificador pero otra definicion es
    -- un conflicto que debe resolver una migracion/onboarding consciente.
    IF EXISTS (
        SELECT 1
        FROM onboarding_config i
        JOIN sagab.periodo_academico p
          ON p.nombre = i.period_name AND p.anio_lectivo = i.academic_year
        WHERE p.fecha_inicio IS DISTINCT FROM i.start_date
           OR p.fecha_fin IS DISTINCT FROM i.end_date
    ) THEN
        RAISE EXCEPTION 'El periodo ya existe con fechas diferentes';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM onboarding_parallels i
        JOIN onboarding_config c ON true
        JOIN sagab.paralelo p
          ON p.nivel = i.nivel AND p.seccion = i.seccion
         AND p.anio_lectivo = c.academic_year
        WHERE p.aforo_maximo IS DISTINCT FROM i.aforo_maximo
    ) THEN
        RAISE EXCEPTION 'Un paralelo ya existe con aforo diferente';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM onboarding_subjects i
        JOIN sagab.materia m ON m.codigo = i.codigo
        WHERE m.nombre IS DISTINCT FROM i.nombre
           OR m.area IS DISTINCT FROM i.area
    ) THEN
        RAISE EXCEPTION 'Una materia ya existe con otra definicion';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM onboarding_fees i
        JOIN onboarding_config c ON true
        JOIN sagab.rubro r
          ON r.anio_lectivo = c.academic_year
         AND lower(r.nombre) = lower(i.nombre)
        WHERE r.tipo::TEXT IS DISTINCT FROM i.tipo
           OR r.valor IS DISTINCT FROM i.valor
    ) THEN
        RAISE EXCEPTION 'Un rubro ya existe con tipo o valor diferente';
    END IF;
END
$validacion$;

INSERT INTO sagab.periodo_academico
    (nombre, anio_lectivo, fecha_inicio, fecha_fin, activo)
SELECT period_name, academic_year, start_date, end_date, false
  FROM onboarding_config
ON CONFLICT (nombre, anio_lectivo) DO NOTHING;

-- Activacion explicita y global: al terminar debe existir exactamente uno.
UPDATE sagab.periodo_academico p
   SET activo = (p.nombre = c.period_name AND p.anio_lectivo = c.academic_year)
  FROM onboarding_config c
 WHERE p.activo IS DISTINCT FROM
       (p.nombre = c.period_name AND p.anio_lectivo = c.academic_year);

INSERT INTO sagab.paralelo (nivel, seccion, anio_lectivo, aforo_maximo)
SELECT p.nivel, p.seccion, c.academic_year, p.aforo_maximo
  FROM onboarding_parallels p
 CROSS JOIN onboarding_config c
ON CONFLICT (nivel, seccion, anio_lectivo) DO NOTHING;

INSERT INTO sagab.materia (codigo, nombre, area)
SELECT codigo, nombre, area
  FROM onboarding_subjects
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO sagab.rubro (tipo, nombre, valor, anio_lectivo)
SELECT f.tipo::sagab.tipo_rubro, f.nombre, f.valor, c.academic_year
  FROM onboarding_fees f
 CROSS JOIN onboarding_config c
 WHERE NOT EXISTS (
     SELECT 1 FROM sagab.rubro r
     WHERE r.anio_lectivo = c.academic_year
       AND lower(r.nombre) = lower(f.nombre)
 );

DO $postcondicion$
BEGIN
    IF (SELECT count(*) FROM sagab.periodo_academico WHERE activo) <> 1 THEN
        RAISE EXCEPTION 'Postcondicion fallida: debe quedar exactamente un periodo activo';
    END IF;
END
$postcondicion$;

COMMIT;

SELECT p.id_periodo, p.nombre, p.anio_lectivo, p.fecha_inicio, p.fecha_fin
  FROM sagab.periodo_academico p
 WHERE p.activo;
