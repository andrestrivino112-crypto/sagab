#!/bin/sh
set -eu

. "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/lib.sh"

state_dir="${SAGAB_STATE_DIR:-$(default_state_dir)}"
current_env="$state_dir/current.env"
previous_env="$state_dir/previous.env"

if [ ! -f "$previous_env" ]; then
    echo "ERROR: no hay release anterior registrada en $state_dir" >&2
    exit 1
fi

if [ -f "$current_env" ]; then
    "$SCRIPT_DIR/backup.sh" "$current_env" "$state_dir/backups"
fi

PRODUCTION_ENV_FILE="$previous_env"
export PRODUCTION_ENV_FILE
"$SCRIPT_DIR/preflight.sh" "$PRODUCTION_ENV_FILE"
compose_cmd pull
compose_cmd up -d --no-deps --remove-orphans --wait --wait-timeout 240 backend frontend
case ",$(env_value COMPOSE_PROFILES)," in
    *,cloudflare,*) compose_cmd up -d --no-deps --wait --wait-timeout 120 cloudflared ;;
esac
"$SCRIPT_DIR/smoke.sh" "$PRODUCTION_ENV_FILE"

umask 077
swap_file="$(mktemp "$state_dir/.release-swap.XXXXXX")"
if [ -f "$current_env" ]; then
    cp "$current_env" "$swap_file"
fi
cp "$previous_env" "$current_env"
if [ -s "$swap_file" ]; then
    cp "$swap_file" "$previous_env"
fi
rm -f "$swap_file"
chmod 600 "$current_env" "$previous_env" 2>/dev/null || true

echo "Rollback de imágenes completado. La base de datos no fue revertida."
