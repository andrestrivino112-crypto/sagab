#!/usr/bin/env bash
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PREFLIGHT="$PROJECT_DIR/deploy/database/preflight-v36.sql"
FLYWAY_CONFIG="$PROJECT_DIR/deploy/database/flyway.toml"

: "${PGDATABASE:?Defina PGDATABASE (debe ser sagab)}"
: "${PGUSER:?Defina PGUSER con el rol propietario/migrador}"
: "${PGPASSFILE:?Defina PGPASSFILE; no pase passwords por argv}"
: "${FLYWAY_URL:?Defina FLYWAY_URL por el gestor de secretos}"
: "${FLYWAY_USER:?Defina FLYWAY_USER con el rol propietario/migrador}"
: "${FLYWAY_PASSWORD:?Defina FLYWAY_PASSWORD por el gestor de secretos}"

if [[ "$PGDATABASE" != "sagab" ]]; then
  echo "ERROR: el baseline solo admite PGDATABASE=sagab." >&2
  exit 1
fi
if [[ "$PGUSER" != "sagab_migrator" || "$FLYWAY_USER" != "sagab_migrator" ]]; then
  echo "ERROR: baseline debe ejecutarse exclusivamente como sagab_migrator." >&2
  exit 1
fi
if [[ ! -f "$PGPASSFILE" ]]; then
  echo "ERROR: PGPASSFILE no existe." >&2
  exit 1
fi
if [[ "$(stat -c '%a' "$PGPASSFILE")" != "600" ]]; then
  echo "ERROR: PGPASSFILE debe tener permisos 600." >&2
  exit 1
fi

command -v psql >/dev/null 2>&1 || { echo "ERROR: falta psql." >&2; exit 1; }
command -v flyway >/dev/null 2>&1 || { echo "ERROR: falta Flyway CLI." >&2; exit 1; }

cd "$PROJECT_DIR"
sha256sum --check database/legacy-manifest.sha256
psql -X -v ON_ERROR_STOP=1 -f "$PREFLIGHT"

flyway -configFiles="$FLYWAY_CONFIG" baseline
flyway -configFiles="$FLYWAY_CONFIG" validate
flyway -configFiles="$FLYWAY_CONFIG" info

echo "Baseline 36 creado. Revise 'flyway info' antes de ejecutar 'flyway migrate'."
