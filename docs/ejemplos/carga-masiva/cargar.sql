-- Carga masiva SOLO PARA PRUEBAS. Crea fichas de estudiante, SIN cuentas de acceso ni
-- enlaces de activación. Todo o nada. Se ejecuta con cargar.sh.
\set ON_ERROR_STOP on
BEGIN;
SELECT set_config('sagab.usuario_app', 'carga-masiva-pruebas', true) \g /dev/null

CREATE TEMP TABLE carga (
  fila bigserial, nombres text, apellidos text, cedula text, nacimiento text, genero text, nivel text,
  seccion text, anio text, procedencia text, direccion text, telefono text, sangre text, medica text,
  rep_nombres text, rep_apellidos text, rep_cedula text, parentesco text, rep_email text,
  rep_telefono text, contacto text, documentos text
) ON COMMIT DROP;

COPY carga(nombres,apellidos,cedula,nacimiento,genero,nivel,seccion,anio,procedencia,direccion,telefono,sangre,medica,rep_nombres,rep_apellidos,rep_cedula,parentesco,rep_email,rep_telefono,contacto,documentos) FROM '/tmp/carga.csv' WITH (FORMAT csv, HEADER true, DELIMITER :'sep', ENCODING 'UTF8');

CREATE FUNCTION pg_temp.cedula_valida(c text) RETURNS boolean LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN c ~ '^[0-9]{10}$' THEN
    substr(c,1,2)::int BETWEEN 1 AND 24 AND substr(c,3,1)::int <= 6 AND
    (10 - (SELECT sum(CASE WHEN v >= 10 THEN v - 9 ELSE v END)
             FROM (SELECT substr(c,i,1)::int * CASE WHEN i % 2 = 1 THEN 2 ELSE 1 END AS v
                     FROM generate_series(1,9) i) d) % 10) % 10 = substr(c,10,1)::int
  ELSE false END
$$;

CREATE TEMP TABLE rechazo ON COMMIT DROP AS
SELECT c.fila + 1 AS linea, e.motivo
FROM carga c
LEFT JOIN sagab.paralelo p ON p.nivel = c.nivel AND p.seccion = c.seccion AND p.anio_lectivo = c.anio
CROSS JOIN LATERAL (VALUES
  ('nombres',            length(coalesce(c.nombres,'')) BETWEEN 3 AND 80),
  ('apellidos',          length(coalesce(c.apellidos,'')) BETWEEN 3 AND 80),
  ('cedula',             pg_temp.cedula_valida(coalesce(c.cedula,''))),
  ('fechaNacimiento',    CASE WHEN c.nacimiento ~ '^(19|20)[0-9]{2}-(0[1-9]|1[0-2])-(0[1-9]|1[0-9]|2[0-8])$'
                                OR c.nacimiento ~ '^(19|20)[0-9]{2}-(0[13-9]|1[0-2])-(29|30)$'
                                OR c.nacimiento ~ '^(19|20)[0-9]{2}-(0[13578]|1[02])-31$'
                              THEN c.nacimiento::date < current_date ELSE false END),
  ('genero',             coalesce(c.genero IN ('M','F','O'), false)),
  ('paralelo',           p.id_paralelo IS NOT NULL),
  ('direccion',          length(coalesce(c.direccion,'')) BETWEEN 8 AND 150),
  ('telefonoEstudiante', coalesce(c.telefono,'') ~ '^(09[0-9]{8}|0[2-7][0-9]{7})?$'),
  ('tipoSangre',         coalesce(c.sangre,'') ~ '^((A|B|AB|O)[+-])?$'),
  ('condicionMedica',    length(coalesce(c.medica,'')) <= 500),
  ('procedencia',        length(coalesce(c.procedencia,'')) <= 150),
  ('representante',      length(coalesce(c.rep_nombres,'')) BETWEEN 3 AND 80
                         AND length(coalesce(c.rep_apellidos,'')) BETWEEN 3 AND 80
                         AND length(coalesce(c.parentesco,'')) BETWEEN 1 AND 30),
  ('representanteCedula', pg_temp.cedula_valida(coalesce(c.rep_cedula,'')) AND c.rep_cedula <> coalesce(c.cedula,'')),
  ('representanteEmail', length(coalesce(c.rep_email,'')) <= 120 AND coalesce(c.rep_email,'') ~ '^[^@ ]+@[^@ ]+\.[^@ ]+$'),
  ('representanteTelefono', coalesce(c.rep_telefono,'') ~ '^(09[0-9]{8}|0[2-7][0-9]{7})$'),
  ('contactoEmergencia', length(coalesce(c.contacto,'')) BETWEEN 5 AND 150),
  ('documentos',         c.documentos = 'cedula_est|partida|foto|conducta')
) AS e(motivo, correcto)
WHERE NOT e.correcto;

INSERT INTO rechazo
SELECT fila + 1, 'cedula repetida en el archivo'
FROM (SELECT fila, row_number() OVER (PARTITION BY cedula ORDER BY fila) AS n FROM carga) r WHERE n > 1;
INSERT INTO rechazo
SELECT c.fila + 1, 'cedula ya registrada' FROM carga c
WHERE EXISTS (SELECT 1 FROM sagab.estudiante e WHERE e.cedula = c.cedula)
   OR EXISTS (SELECT 1 FROM sagab.usuario u WHERE u.cedula = c.cedula);

SELECT count(*) > 0 AS hay_errores FROM rechazo \gset
\if :hay_errores
  \echo 'CARGA RECHAZADA. No se guardó ningún registro. Primeros errores:'
  SELECT linea, motivo FROM rechazo ORDER BY linea LIMIT 10;
  ROLLBACK;
  DO $$ BEGIN RAISE EXCEPTION 'Corrija el CSV y repita la carga'; END $$;
\endif

WITH nuevos AS (
  SELECT nextval('sagab.estudiante_codigo_seq')::text AS n, c.* FROM carga c ORDER BY c.fila
)
INSERT INTO sagab.estudiante (codigo, cedula, nombres, apellidos, fecha_nacimiento, genero, id_paralelo, telefono,
  tipo_sangre, condicion_medica, institucion_procedencia, contacto_emergencia, documentos_entregados,
  representante_nombres, representante_apellidos, representante_cedula, parentesco, representante_email,
  representante_telefono, direccion)
SELECT 'EST-' || lpad(c.n, greatest(4, length(c.n)), '0'), c.cedula, c.nombres, c.apellidos, c.nacimiento::date,
  c.genero, p.id_paralelo, c.telefono, c.sangre, c.medica, c.procedencia, c.contacto,
  replace(c.documentos, '|', ','), c.rep_nombres, c.rep_apellidos, c.rep_cedula, c.parentesco,
  lower(c.rep_email), c.rep_telefono, c.direccion
FROM nuevos c
JOIN sagab.paralelo p ON p.nivel = c.nivel AND p.seccion = c.seccion AND p.anio_lectivo = c.anio;

\echo 'Registros cargados:' :ROW_COUNT
COMMIT;
ANALYZE sagab.estudiante;
SELECT count(*) AS total_estudiantes FROM sagab.estudiante;
