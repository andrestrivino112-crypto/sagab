#!/usr/bin/env bash
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
FLYWAY_CONFIG="$PROJECT_DIR/deploy/database/flyway.toml"

: "${PGDATABASE:?Defina PGDATABASE=sagab}"
: "${PGUSER:?Defina PGUSER con el rol propietario/migrador}"
: "${PGPASSFILE:?Defina PGPASSFILE; no pase passwords por argv}"
: "${FLYWAY_URL:?Defina FLYWAY_URL por el gestor de secretos}"
: "${FLYWAY_USER:?Defina FLYWAY_USER con el rol propietario/migrador}"
: "${FLYWAY_PASSWORD:?Defina FLYWAY_PASSWORD por el gestor de secretos}"

if [[ "$PGDATABASE" != "sagab" ]]; then
  echo "ERROR: el migrador solo admite PGDATABASE=sagab." >&2
  exit 1
fi
if [[ "$PGUSER" != "sagab_migrator" || "$FLYWAY_USER" != "sagab_migrator" ]]; then
  echo "ERROR: Flyway debe ejecutarse exclusivamente como sagab_migrator." >&2
  exit 1
fi
if [[ ! -f "$PGPASSFILE" || "$(stat -c '%a' "$PGPASSFILE")" != "600" ]]; then
  echo "ERROR: PGPASSFILE debe existir y tener permisos 600." >&2
  exit 1
fi

command -v psql >/dev/null 2>&1 || { echo "ERROR: falta psql." >&2; exit 1; }
command -v flyway >/dev/null 2>&1 || { echo "ERROR: falta Flyway CLI." >&2; exit 1; }

if [[ "$(psql -X -Atqc "SELECT count(*) FROM sagab.flyway_schema_history WHERE version = '36' AND success")" != "1" ]]; then
  echo "ERROR: falta el baseline exitoso y unico de version 36." >&2
  exit 1
fi

cd "$PROJECT_DIR"
sha256sum --check database/legacy-manifest.sha256
flyway -configFiles="$FLYWAY_CONFIG" validate
flyway -configFiles="$FLYWAY_CONFIG" info
flyway -configFiles="$FLYWAY_CONFIG" migrate
flyway -configFiles="$FLYWAY_CONFIG" validate

# Prepara el mes vigente y tres meses futuros. No elimina registros; si el
# DEFAULT excede el limite, falla y exige una ventana de mantenimiento mayor.
psql -X -v ON_ERROR_STOP=1 \
  --command="SELECT * FROM auditoria.fn_preparar_horizonte_particiones(3, 100000);"

flyway -configFiles="$FLYWAY_CONFIG" info
echo "Migraciones aplicadas. Ejecute bootstrap-admin.sh si no existe un SUPER_ADMIN propio."
