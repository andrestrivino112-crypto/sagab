#!/bin/sh
set -eu

: "${SAGAB_POSTGRES_PASSWORD:?SAGAB_POSTGRES_PASSWORD es obligatorio}"
: "${SAGAB_DB_MIGRATOR_PASSWORD:?SAGAB_DB_MIGRATOR_PASSWORD es obligatorio}"

script_dir="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
export PGHOST="${PGHOST:-database}"
export PGPORT="${PGPORT:-5432}"
export PGDATABASE="${PGDATABASE:-sagab}"
export PGSSLMODE="${PGSSLMODE:-disable}"

# Detecta instalaciones locales anteriores a v36 y completa únicamente los
# puentes aditivos 33-36. Nunca se ejecuta este puente si ya existe Flyway.
export PGPASSWORD="$SAGAB_POSTGRES_PASSWORD"
history_table="$(psql -X -At -U postgres \
  -c "SELECT COALESCE(to_regclass('sagab.flyway_schema_history')::text, '')")"

if [ -z "$history_table" ]; then
  has_v33="$(psql -X -At -U postgres -c \
    "SELECT to_regclass('sagab.solicitud_cambio_nota') IS NOT NULL
       AND EXISTS (SELECT 1 FROM information_schema.columns
                    WHERE table_schema='sagab' AND table_name='calificacion'
                      AND column_name='origen')")"
  [ "$has_v33" = "t" ] || psql -X -v ON_ERROR_STOP=1 -U postgres \
    --file=/opt/sagab/legacy/33_solicitudes_cambio_nota.sql

  has_v34="$(psql -X -At -U postgres -c \
    "SELECT EXISTS (SELECT 1 FROM pg_enum e JOIN pg_type t ON t.oid=e.enumtypid
                     JOIN pg_namespace n ON n.oid=t.typnamespace
                     WHERE n.nspname='sagab' AND t.typname='tipo_notificacion'
                       AND e.enumlabel='CALENDARIO')")"
  [ "$has_v34" = "t" ] || psql -X -v ON_ERROR_STOP=1 -U postgres \
    --file=/opt/sagab/legacy/34_notificacion_calendario.sql

  has_v35="$(psql -X -At -U postgres -c \
    "SELECT count(*) = 7 FROM information_schema.columns
      WHERE table_schema='sagab' AND table_name='estudiante'
        AND column_name IN ('representante_nombres','representante_apellidos',
          'representante_cedula','parentesco','representante_email',
          'representante_telefono','direccion')")"
  [ "$has_v35" = "t" ] || psql -X -v ON_ERROR_STOP=1 -U postgres \
    --file=/opt/sagab/legacy/35_matricula_representante_sin_cuenta.sql

  has_v36="$(psql -X -At -U postgres -c \
    "SELECT EXISTS (SELECT 1 FROM information_schema.columns
                     WHERE table_schema='sagab' AND table_name='usuario'
                       AND column_name='eliminada_en')
        AND EXISTS (SELECT 1 FROM pg_enum e JOIN pg_type t ON t.oid=e.enumtypid
                    JOIN pg_namespace n ON n.oid=t.typnamespace
                    WHERE n.nspname='auditoria' AND t.typname='tipo_operacion'
                      AND e.enumlabel='CUENTA_ELIMINADA')")"
  [ "$has_v36" = "t" ] || psql -X -v ON_ERROR_STOP=1 -U postgres \
    --file=/opt/sagab/legacy/36_eliminacion_segura_cuentas.sql
fi

# El provisionamiento deja un owner NOLOGIN y un migrador limitado después de
# cualquier puente legado, antes de que Flyway toque el esquema.
psql -X -v ON_ERROR_STOP=1 -U postgres \
  --file="$script_dir/provision-from-env.sql"

export PGPASSWORD="$SAGAB_DB_MIGRATOR_PASSWORD"
history_table="$(psql -X -At -U sagab_migrator \
  -c "SELECT COALESCE(to_regclass('sagab.flyway_schema_history')::text, '')")"

case "$history_table" in
  "")
    # baselineOnMigrate solo se permite después de demostrar que la base es
    # exactamente el legado v36. Así no se enmascara una instalación parcial.
    psql -X -v ON_ERROR_STOP=1 -U sagab_migrator \
      --file="$script_dir/preflight-v36.sql"
    ;;
  flyway_schema_history|sagab.flyway_schema_history)
    echo "SAGAB local: historial Flyway existente; la migración validará checksums."
    ;;
  *)
    echo "ERROR: respuesta inesperada al comprobar Flyway: $history_table" >&2
    exit 1
    ;;
esac

unset PGPASSWORD SAGAB_POSTGRES_PASSWORD SAGAB_DB_MIGRATOR_PASSWORD
