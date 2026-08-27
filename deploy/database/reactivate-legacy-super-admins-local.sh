#!/usr/bin/env bash
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SQL_FILE="$PROJECT_DIR/deploy/database/reactivate-legacy-super-admin.sql"
SAGAB_PUBLIC_URL="${SAGAB_PUBLIC_URL:-http://localhost:8088}"
SAGAB_ACTIVATION_MINUTES="${SAGAB_ACTIVATION_MINUTES:-30}"

for command_name in docker openssl htpasswd awk sed tr; do
  command -v "$command_name" >/dev/null 2>&1 || {
    echo "ERROR: falta $command_name." >&2
    exit 1
  }
done

case "$SAGAB_PUBLIC_URL" in
  http://localhost:*|https://*) ;;
  *) echo "ERROR: SAGAB_PUBLIC_URL debe usar HTTPS o localhost." >&2; exit 1 ;;
esac

reactivar() {
  local legacy_username="$1"
  local legacy_email="$2"
  local activation_token activation_hash disabled_password disabled_hash

  activation_token="$(openssl rand -hex 32)"
  activation_hash="$(printf '%s' "$activation_token" | openssl dgst -sha256 -r | awk '{print $1}')"
  disabled_password="$(openssl rand -hex 48)"
  disabled_hash="$(printf '%s\n' "$disabled_password" | htpasswd -niBC 12 '' | sed 's/^://' | tr -d '\n')"
  unset disabled_password

  export SAGAB_REACTIVATE_USERNAME="$legacy_username"
  export SAGAB_REACTIVATE_EMAIL="$legacy_email"
  export SAGAB_REACTIVATE_DISABLED_HASH="$disabled_hash"
  export SAGAB_REACTIVATE_TOKEN_HASH="$activation_hash"
  export SAGAB_REACTIVATE_MINUTES="$SAGAB_ACTIVATION_MINUTES"

  {
    printf '%s\n' \
      '\getenv legacy_username SAGAB_REACTIVATE_USERNAME' \
      '\getenv legacy_email SAGAB_REACTIVATE_EMAIL' \
      '\getenv disabled_password_hash SAGAB_REACTIVATE_DISABLED_HASH' \
      '\getenv activation_token_hash SAGAB_REACTIVATE_TOKEN_HASH' \
      '\getenv activation_minutes SAGAB_REACTIVATE_MINUTES'
    command cat "$SQL_FILE"
  } | docker compose --env-file "$PROJECT_DIR/.env" --project-directory "$PROJECT_DIR" \
      exec -T \
      -e SAGAB_REACTIVATE_USERNAME -e SAGAB_REACTIVATE_EMAIL \
      -e SAGAB_REACTIVATE_DISABLED_HASH -e SAGAB_REACTIVATE_TOKEN_HASH \
      -e SAGAB_REACTIVATE_MINUTES database \
      psql -X -v ON_ERROR_STOP=1 -U postgres -d sagab >/dev/null

  printf '%s\n%s/#/activar-cuenta?token=%s\n\n' "$legacy_username" "$SAGAB_PUBLIC_URL" "$activation_token"
  unset activation_token activation_hash disabled_hash
  unset SAGAB_REACTIVATE_USERNAME SAGAB_REACTIVATE_EMAIL
  unset SAGAB_REACTIVATE_DISABLED_HASH SAGAB_REACTIVATE_TOKEN_HASH
  unset SAGAB_REACTIVATE_MINUTES
}

printf 'ENLACES DE ACTIVACIÓN DE UN SOLO USO (vigencia: %s minutos):\n\n' "$SAGAB_ACTIVATION_MINUTES"
reactivar 'triviño' 'trivino.superadmin@bellini.edu.ec'
reactivar 'rea' 'rea.superadmin@bellini.edu.ec'
