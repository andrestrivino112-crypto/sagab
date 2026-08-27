\set ON_ERROR_STOP on

BEGIN;
SET LOCAL ROLE sagab_owner;

WITH usuario_nuevo AS (
    INSERT INTO sagab.usuario
        (username, email, hash_password, nombres, apellidos, estado)
    VALUES
        ('ci_db_operator', 'ci-db-operator@example.invalid',
         'TEST_ONLY_DISABLED_NO_LOGIN', 'CI', 'Database', 'INACTIVO')
    RETURNING id_usuario
), estudiante_nuevo AS (
    INSERT INTO sagab.estudiante
        (codigo, nombres, apellidos, fecha_nacimiento, id_paralelo)
    SELECT 'CI-DB-001', 'CI', 'Student', DATE '2015-01-01', p.id_paralelo
      FROM sagab.paralelo p
      JOIN sagab.periodo_academico pa ON pa.anio_lectivo = p.anio_lectivo
     WHERE pa.activo
     ORDER BY p.id_paralelo
     LIMIT 1
    RETURNING id_estudiante
), obligacion_nueva AS (
    INSERT INTO sagab.obligacion_pago
        (id_estudiante, id_rubro, mes, valor, fecha_vencimiento, estado)
    SELECT e.id_estudiante, r.id_rubro, date_trunc('month', current_date)::DATE,
           100.00, current_date + 10, 'PENDIENTE'
      FROM estudiante_nuevo e
      JOIN sagab.rubro r ON r.anio_lectivo = (
          SELECT anio_lectivo FROM sagab.periodo_academico WHERE activo
      )
     ORDER BY r.id_rubro
     LIMIT 1
    RETURNING id_obligacion
)
INSERT INTO sagab.pago
    (id_obligacion, valor_pagado, metodo, numero_recibo,
     registrado_por, estado_revision)
SELECT o.id_obligacion, v.valor, 'EFECTIVO', v.recibo,
       u.id_usuario, 'EN_REVISION'
  FROM obligacion_nueva o
 CROSS JOIN usuario_nuevo u
 CROSS JOIN (VALUES
     (60.00::NUMERIC(8,2), 'CI-CONCURRENT-A'),
     (60.00::NUMERIC(8,2), 'CI-CONCURRENT-B')
 ) AS v(valor, recibo);

COMMIT;

SELECT id_pago, numero_recibo
  FROM sagab.pago
 WHERE numero_recibo IN ('CI-CONCURRENT-A', 'CI-CONCURRENT-B')
 ORDER BY numero_recibo;
