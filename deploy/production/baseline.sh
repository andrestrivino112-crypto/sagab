#!/bin/sh
set -eu

. "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/lib.sh"

PRODUCTION_ENV_FILE="${1:-${SAGAB_PRODUCTION_ENV_FILE:-}}"
if [ -z "$PRODUCTION_ENV_FILE" ] || [ ! -f "$PRODUCTION_ENV_FILE" ]; then
    echo "Uso: $0 /ruta/segura/production.env" >&2
    exit 64
fi
PRODUCTION_ENV_FILE="$(CDPATH= cd -- "$(dirname -- "$PRODUCTION_ENV_FILE")" && pwd)/$(basename -- "$PRODUCTION_ENV_FILE")"
export PRODUCTION_ENV_FILE

"$SCRIPT_DIR/preflight.sh" "$PRODUCTION_ENV_FILE"

echo "Verificando que los scripts legados 01-36 no fueron alterados..."
(
    cd "$ROOT_DIR"
    sha256sum --check database/legacy-manifest.sha256
)

echo "Iniciando únicamente PostgreSQL..."
compose_cmd up -d --wait --wait-timeout 180 database

echo "Provisionando la identidad efímera sagab_migrator..."
migrator_open=true
close_migrator() {
    if [ "$migrator_open" = true ]; then
        compose_cmd run --rm --no-deps migration-close || {
            echo "ERROR: no se pudo cerrar sagab_migrator; intervenga antes de continuar" >&2
            return 1
        }
        migrator_open=false
    fi
}
trap 'close_migrator' EXIT HUP INT TERM
compose_cmd run --rm --no-deps role-provision

echo "Ejecutando preflight SAGAB v36 de solo lectura..."
compose_cmd exec -T database psql -X -U postgres -d sagab -v ON_ERROR_STOP=1 \
    < "$ROOT_DIR/deploy/database/preflight-v36.sql"

echo "Registrando baseline Flyway 36..."
compose_cmd run --rm --no-deps migration baseline

echo "Cerrando la ventana del migrador..."
close_migrator
trap - EXIT HUP INT TERM

echo "Baseline Flyway 36 completado. Continúe con migrate-only.sh."
