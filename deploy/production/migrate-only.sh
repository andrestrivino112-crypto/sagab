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

state_dir="${SAGAB_STATE_DIR:-$(default_state_dir)}"
umask 077
mkdir -p "$state_dir/backups"

if [ -n "$(compose_cmd ps -q database 2>/dev/null || true)" ]; then
    echo "Creando backup lógico antes de migrar..."
    "$SCRIPT_DIR/backup.sh" "$PRODUCTION_ENV_FILE" "$state_dir/backups"
fi

compose_cmd pull database migration
compose_cmd up -d --wait --wait-timeout 180 database

migrator_open=false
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

migrator_open=true
compose_cmd run --rm --no-deps role-provision
compose_cmd run --rm --no-deps migration migrate
close_migrator
trap - EXIT HUP INT TERM

echo "Migraciones listas. Ejecute onboard.sh y bootstrap-admin.sh antes del primer deploy comercial."
