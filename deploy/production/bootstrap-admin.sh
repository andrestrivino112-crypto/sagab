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

: "${SAGAB_BOOTSTRAP_USERNAME:?Exporte SAGAB_BOOTSTRAP_USERNAME}"
: "${SAGAB_BOOTSTRAP_EMAIL:?Exporte SAGAB_BOOTSTRAP_EMAIL}"
: "${SAGAB_BOOTSTRAP_NOMBRES:?Exporte SAGAB_BOOTSTRAP_NOMBRES}"
: "${SAGAB_BOOTSTRAP_APELLIDOS:?Exporte SAGAB_BOOTSTRAP_APELLIDOS}"
SAGAB_BOOTSTRAP_ACTIVATION_MINUTES="${SAGAB_BOOTSTRAP_ACTIVATION_MINUTES:-30}"

bootstrap_identity="$(printf '%s%s' "$SAGAB_BOOTSTRAP_USERNAME" "$SAGAB_BOOTSTRAP_EMAIL" | tr '[:upper:]' '[:lower:]')"
case "$bootstrap_identity" in
    *ejemplo*|*example*|*bellini*|*reemplazar*)
        echo "ERROR: la identidad bootstrap conserva un valor genérico o de desarrollo" >&2
        exit 1
        ;;
esac
unset bootstrap_identity

for command_name in openssl htpasswd awk sed tr; do
    command -v "$command_name" >/dev/null 2>&1 || {
        echo "ERROR: falta $command_name en el host para crear el bootstrap seguro" >&2
        exit 1
    }
done

"$SCRIPT_DIR/preflight.sh" "$PRODUCTION_ENV_FILE"
compose_cmd up -d --wait --wait-timeout 180 database

umask 077
activation_token="$(openssl rand -hex 32)"
activation_hash="$(printf '%s' "$activation_token" | openssl dgst -sha256 -r | awk '{print $1}')"
disabled_password="$(openssl rand -hex 48)"
disabled_hash="$(printf '%s\n' "$disabled_password" | htpasswd -niBC 12 '' | sed 's/^://' | tr -d '\n')"
unset disabled_password

case "$activation_hash" in
    *[!0-9a-f]*|"") echo "ERROR: no se pudo generar SHA-256" >&2; exit 1 ;;
esac
[ "${#activation_hash}" -eq 64 ] || { echo "ERROR: SHA-256 de activación inválido" >&2; exit 1; }
case "$disabled_hash" in
    \$2[aby]\$12\$*) ;;
    *) echo "ERROR: no se pudo generar BCrypt costo 12" >&2; exit 1 ;;
esac

SAGAB_PSQL_BOOTSTRAP_USERNAME="$SAGAB_BOOTSTRAP_USERNAME"
SAGAB_PSQL_BOOTSTRAP_EMAIL="$SAGAB_BOOTSTRAP_EMAIL"
SAGAB_PSQL_BOOTSTRAP_NOMBRES="$SAGAB_BOOTSTRAP_NOMBRES"
SAGAB_PSQL_BOOTSTRAP_APELLIDOS="$SAGAB_BOOTSTRAP_APELLIDOS"
SAGAB_PSQL_DISABLED_PASSWORD_HASH="$disabled_hash"
SAGAB_PSQL_ACTIVATION_TOKEN_HASH="$activation_hash"
SAGAB_PSQL_ACTIVATION_MINUTES="$SAGAB_BOOTSTRAP_ACTIVATION_MINUTES"
export SAGAB_PSQL_BOOTSTRAP_USERNAME SAGAB_PSQL_BOOTSTRAP_EMAIL
export SAGAB_PSQL_BOOTSTRAP_NOMBRES SAGAB_PSQL_BOOTSTRAP_APELLIDOS
export SAGAB_PSQL_DISABLED_PASSWORD_HASH SAGAB_PSQL_ACTIVATION_TOKEN_HASH
export SAGAB_PSQL_ACTIVATION_MINUTES

{
    printf '%s\n' \
        '\getenv bootstrap_username SAGAB_PSQL_BOOTSTRAP_USERNAME' \
        '\getenv bootstrap_email SAGAB_PSQL_BOOTSTRAP_EMAIL' \
        '\getenv bootstrap_nombres SAGAB_PSQL_BOOTSTRAP_NOMBRES' \
        '\getenv bootstrap_apellidos SAGAB_PSQL_BOOTSTRAP_APELLIDOS' \
        '\getenv disabled_password_hash SAGAB_PSQL_DISABLED_PASSWORD_HASH' \
        '\getenv activation_token_hash SAGAB_PSQL_ACTIVATION_TOKEN_HASH' \
        '\getenv activation_minutes SAGAB_PSQL_ACTIVATION_MINUTES'
    cat "$ROOT_DIR/deploy/database/bootstrap-admin.sql"
} | compose_cmd exec -T \
    -e SAGAB_PSQL_BOOTSTRAP_USERNAME -e SAGAB_PSQL_BOOTSTRAP_EMAIL \
    -e SAGAB_PSQL_BOOTSTRAP_NOMBRES -e SAGAB_PSQL_BOOTSTRAP_APELLIDOS \
    -e SAGAB_PSQL_DISABLED_PASSWORD_HASH -e SAGAB_PSQL_ACTIVATION_TOKEN_HASH \
    -e SAGAB_PSQL_ACTIVATION_MINUTES database sh -c '
        export PGPASSWORD="$(cat /run/secrets/sagab_postgres_password)"
        exec psql -X -v ON_ERROR_STOP=1 -h 127.0.0.1 -U postgres -d sagab
    '

unset SAGAB_PSQL_BOOTSTRAP_USERNAME SAGAB_PSQL_BOOTSTRAP_EMAIL
unset SAGAB_PSQL_BOOTSTRAP_NOMBRES SAGAB_PSQL_BOOTSTRAP_APELLIDOS
unset SAGAB_PSQL_DISABLED_PASSWORD_HASH SAGAB_PSQL_ACTIVATION_TOKEN_HASH
unset SAGAB_PSQL_ACTIVATION_MINUTES

unset activation_hash disabled_hash
printf '\nTOKEN DE ACTIVACIÓN (se muestra una sola vez):\n%s\n\n' "$activation_token"
echo "Entréguelo por un canal separado y complete /activar-cuenta antes de que expire."
unset activation_token
