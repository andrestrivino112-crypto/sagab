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
current_env="$state_dir/current.env"
previous_env="$state_dir/previous.env"
umask 077
mkdir -p "$state_dir"

if [ -f "$current_env" ]; then
    cp "$current_env" "$previous_env"
fi

if [ -n "$(compose_cmd ps -q database 2>/dev/null || true)" ]; then
    echo "Creando backup lógico previo al despliegue..."
    "$SCRIPT_DIR/backup.sh" "$PRODUCTION_ENV_FILE" "$state_dir/backups"
fi

echo "Descargando imágenes de la release..."
compose_cmd pull

echo "Abriendo una ventana Flyway mínima..."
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

echo "Comprobando onboarding antes de arrancar la aplicación..."
compose_cmd run --rm --no-deps onboarding-check

cloudflare_enabled=false
case ",$(env_value COMPOSE_PROFILES)," in
    *,cloudflare,*) cloudflare_enabled=true ;;
esac

echo "Aplicando release sin eliminar volúmenes..."
if compose_cmd up -d --no-deps --remove-orphans --wait --wait-timeout 240 backend frontend \
    && { [ "$cloudflare_enabled" != true ] \
         || compose_cmd up -d --no-deps --wait --wait-timeout 120 cloudflared; } \
    && "$SCRIPT_DIR/smoke.sh" "$PRODUCTION_ENV_FILE"; then
    cp "$PRODUCTION_ENV_FILE" "$current_env"
    chmod 600 "$current_env"
    echo "Despliegue de producción completado"
    exit 0
fi

echo "ERROR: la release no superó salud/smoke test" >&2
if [ -f "$previous_env" ]; then
    echo "Restaurando automáticamente las imágenes de la release anterior..." >&2
    PRODUCTION_ENV_FILE="$previous_env"
    export PRODUCTION_ENV_FILE
    compose_cmd pull
    compose_cmd up -d --no-deps --remove-orphans --wait --wait-timeout 240 backend frontend
    if [ "$cloudflare_enabled" = true ]; then
        compose_cmd up -d --no-deps --wait --wait-timeout 120 cloudflared
    fi
    "$SCRIPT_DIR/smoke.sh" "$previous_env"
    echo "Rollback de aplicación completado; la base de datos no fue revertida" >&2
else
    echo "No existe una release anterior registrada; revise logs sin borrar volúmenes" >&2
fi
exit 1
