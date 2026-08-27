#!/bin/sh
set -eu

secret_path=/run/secrets/sagab_migrator_password
if [ ! -r "$secret_path" ] || [ ! -s "$secret_path" ]; then
    echo "ERROR: secreto sagab_migrator ausente o vacío para Flyway" >&2
    exit 1
fi

FLYWAY_PASSWORD="$(cat "$secret_path")"
export FLYWAY_PASSWORD

case "${1:-migrate}" in
    baseline)
        # baseline.sh ejecuta antes el preflight SQL de solo lectura y verifica
        # el manifiesto legado. Esta orden nunca se invoca automáticamente.
        exec flyway baseline
        ;;
    migrate)
        flyway validate
        flyway info
        flyway migrate
        flyway validate
        flyway info
        ;;
    info)
        exec flyway info
        ;;
    *)
        echo "ERROR: operación Flyway no permitida: $1" >&2
        exit 64
        ;;
esac
