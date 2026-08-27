#!/bin/sh
set -eu

. "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/lib.sh"

PRODUCTION_ENV_FILE="${1:-${SAGAB_PRODUCTION_ENV_FILE:-}}"
if [ -z "$PRODUCTION_ENV_FILE" ] || [ ! -f "$PRODUCTION_ENV_FILE" ]; then
    echo "Uso: $0 /ruta/segura/production.env [directorio-backup]" >&2
    exit 64
fi
PRODUCTION_ENV_FILE="$(CDPATH= cd -- "$(dirname -- "$PRODUCTION_ENV_FILE")" && pwd)/$(basename -- "$PRODUCTION_ENV_FILE")"
export PRODUCTION_ENV_FILE

state_dir="${SAGAB_STATE_DIR:-$(default_state_dir)}"
backup_dir="${2:-$state_dir/backups}"
umask 077
mkdir -p "$backup_dir"

timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
final_file="$backup_dir/sagab-$timestamp.dump"
partial_file="$backup_dir/.sagab-$timestamp.partial"
trap 'rm -f "$partial_file"' EXIT HUP INT TERM

database_id="$(compose_cmd ps -q database)"
[ -n "$database_id" ] || { echo "ERROR: database no está creada" >&2; exit 1; }

compose_cmd exec -T database pg_dump \
    --username postgres --dbname sagab --format=custom --no-owner --no-acl > "$partial_file"
[ -s "$partial_file" ] || { echo "ERROR: pg_dump produjo un archivo vacío" >&2; exit 1; }

mv "$partial_file" "$final_file"
sha256sum "$final_file" > "$final_file.sha256"
trap - EXIT HUP INT TERM
echo "$final_file"

