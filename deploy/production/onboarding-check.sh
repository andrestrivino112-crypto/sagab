#!/bin/sh
set -eu

secret_path=/run/secrets/sagab_postgres_password
if [ ! -r "$secret_path" ] || [ ! -s "$secret_path" ]; then
    echo "ERROR: secreto PostgreSQL ausente o vacío para comprobar onboarding" >&2
    exit 1
fi

PGPASSWORD="$(cat "$secret_path")"
export PGPASSWORD

result="$(psql -X -A -t -q -v ON_ERROR_STOP=1 <<'SQL'
SELECT CASE WHEN
    (SELECT count(*) FROM sagab.periodo_academico WHERE activo) = 1
    AND EXISTS (SELECT 1 FROM sagab.paralelo)
    AND EXISTS (SELECT 1 FROM sagab.materia)
    AND EXISTS (SELECT 1 FROM sagab.rubro)
    AND EXISTS (
        SELECT 1
          FROM sagab.usuario u
          JOIN sagab.usuario_rol ur ON ur.id_usuario = u.id_usuario
          JOIN sagab.rol r ON r.id_rol = ur.id_rol
         WHERE r.codigo = 'SUPER_ADMIN'
           AND u.estado = 'ACTIVO'
           AND u.eliminada_en IS NULL
    )
    AND NOT EXISTS (
        SELECT 1
          FROM sagab.usuario u
         WHERE u.estado = 'ACTIVO'
           AND u.eliminada_en IS NULL
           AND lower(u.email) IN (
               'trivino.superadmin@bellini.edu.ec',
               'rea.superadmin@bellini.edu.ec'
           )
    )
THEN 'ready' ELSE 'incomplete' END;
SQL
)"

if [ "$result" != "ready" ]; then
    echo "ERROR: onboarding comercial incompleto." >&2
    echo "Debe existir exactamente un período activo, catálogos académicos/financieros y un SUPER_ADMIN propio." >&2
    echo "Ejecute el onboarding y bootstrap documentados; no reactive cuentas semilla Bellini." >&2
    echo "Consulte deploy/production/README.md antes de volver a desplegar." >&2
    exit 1
fi

echo "Onboarding comercial: OK"
