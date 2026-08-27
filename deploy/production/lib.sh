#!/bin/sh

SCRIPT_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
ROOT_DIR="$(CDPATH= cd -- "$SCRIPT_DIR/../.." && pwd)"
COMPOSE_FILE="$ROOT_DIR/compose.production.yaml"

env_value() {
    key="$1"
    value="$(awk -v key="$key" '
        $0 !~ /^[[:space:]]*#/ && index($0, key "=") == 1 {
            sub("^[^=]*=", "")
            print
            exit
        }
    ' "$PRODUCTION_ENV_FILE")"
    case "$value" in
        \"*\") value=${value#\"}; value=${value%\"} ;;
        \'*\') value=${value#\'}; value=${value%\'} ;;
    esac
    printf '%s' "$value"
}

compose_cmd() {
    docker compose --project-directory "$ROOT_DIR" \
        -f "$COMPOSE_FILE" --env-file "$PRODUCTION_ENV_FILE" "$@"
}

default_state_dir() {
    if [ -n "${XDG_STATE_HOME:-}" ]; then
        printf '%s/sagab-production' "$XDG_STATE_HOME"
    else
        printf '%s/.local/state/sagab-production' "${HOME:?HOME no está definido}"
    fi
}

