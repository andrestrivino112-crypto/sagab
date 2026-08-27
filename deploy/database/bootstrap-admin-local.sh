#!/usr/bin/env bash
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SQL_FILE="$PROJECT_DIR/deploy/database/bootstrap-admin.sql"

: "${SAGAB_BOOTSTRAP_USERNAME:?Defina SAGAB_BOOTSTRAP_USERNAME}"
: "${SAGAB_BOOTSTRAP_EMAIL:?Defina SAGAB_BOOTSTRAP_EMAIL}"
: "${SAGAB_BOOTSTRAP_NOMBRES:?Defina SAGAB_BOOTSTRAP_NOMBRES}"
: "${SAGAB_BOOTSTRAP_APELLIDOS:?Defina SAGAB_BOOTSTRAP_APELLIDOS}"
SAGAB_BOOTSTRAP_ACTIVATION_MINUTES="${SAGAB_BOOTSTRAP_ACTIVATION_MINUTES:-30}"

for command_name in docker openssl htpasswd awk sed tr; do
  command -v "$command_name" >/dev/null 2>&1 || {
    echo "ERROR: falta $command_name." >&2
    exit 1
  }
done

database_container="$(docker compose --env-file "$PROJECT_DIR/.env" \
  --project-directory "$PROJECT_DIR" ps -q database)"
if [[ -z "$database_container" ]] \
   || [[ "$(docker inspect --format '{{.State.Running}}' "$database_container")" != "true" ]]; then
  echo "ERROR: primero levante la base local con docker compose --env-file .env up -d." >&2
  exit 1
fi

activation_token="$(openssl rand -hex 32)"
activation_hash="$(printf '%s' "$activation_token" | openssl dgst -sha256 -r | awk '{print $1}')"
disabled_password="$(openssl rand -hex 48)"
disabled_hash="$(printf '%s\n' "$disabled_password" | htpasswd -niBC 12 '' | sed 's/^://' | tr -d '\n')"
unset disabled_password

if [[ ! "$activation_hash" =~ ^[0-9a-f]{64}$ ]] \
   || [[ ! "$disabled_hash" =~ ^\$2[aby]\$12\$[./A-Za-z0-9]{53}$ ]]; then
  echo "ERROR: no se pudieron generar las credenciales bootstrap seguras." >&2
  exit 1
fi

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
  cat "$SQL_FILE"
} | docker compose --env-file "$PROJECT_DIR/.env" --project-directory "$PROJECT_DIR" \
  exec -T \
    -e SAGAB_PSQL_BOOTSTRAP_USERNAME -e SAGAB_PSQL_BOOTSTRAP_EMAIL \
    -e SAGAB_PSQL_BOOTSTRAP_NOMBRES -e SAGAB_PSQL_BOOTSTRAP_APELLIDOS \
    -e SAGAB_PSQL_DISABLED_PASSWORD_HASH -e SAGAB_PSQL_ACTIVATION_TOKEN_HASH \
    -e SAGAB_PSQL_ACTIVATION_MINUTES database \
    psql -X -v ON_ERROR_STOP=1 -U postgres -d sagab

unset SAGAB_PSQL_BOOTSTRAP_USERNAME SAGAB_PSQL_BOOTSTRAP_EMAIL
unset SAGAB_PSQL_BOOTSTRAP_NOMBRES SAGAB_PSQL_BOOTSTRAP_APELLIDOS
unset SAGAB_PSQL_DISABLED_PASSWORD_HASH SAGAB_PSQL_ACTIVATION_TOKEN_HASH
unset SAGAB_PSQL_ACTIVATION_MINUTES activation_hash disabled_hash

printf '\nTOKEN DE ACTIVACIÓN LOCAL (se muestra una sola vez):\n%s\n\n' "$activation_token"
echo "Abra http://localhost:8088/#/activar-cuenta?token=TOKEN y complete la contraseña."
unset activation_token
