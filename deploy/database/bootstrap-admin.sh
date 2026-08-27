#!/usr/bin/env bash
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SQL_FILE="$PROJECT_DIR/deploy/database/bootstrap-admin.sql"

: "${PGDATABASE:?Defina PGDATABASE=sagab}"
: "${PGUSER:?Defina PGUSER con el rol propietario/migrador}"
: "${PGPASSFILE:?Defina PGPASSFILE; no pase passwords por argv}"
: "${SAGAB_BOOTSTRAP_USERNAME:?Defina el username inicial propio del cliente}"
: "${SAGAB_BOOTSTRAP_EMAIL:?Defina el email inicial propio del cliente}"
: "${SAGAB_BOOTSTRAP_NOMBRES:?Defina nombres del responsable}"
: "${SAGAB_BOOTSTRAP_APELLIDOS:?Defina apellidos del responsable}"

SAGAB_BOOTSTRAP_ACTIVATION_MINUTES="${SAGAB_BOOTSTRAP_ACTIVATION_MINUTES:-30}"

if [[ "$PGDATABASE" != "sagab" ]]; then
  echo "ERROR: el bootstrap solo admite PGDATABASE=sagab." >&2
  exit 1
fi
if [[ ! -f "$PGPASSFILE" || "$(stat -c '%a' "$PGPASSFILE")" != "600" ]]; then
  echo "ERROR: PGPASSFILE debe existir y tener permisos 600." >&2
  exit 1
fi

command -v psql >/dev/null 2>&1 || { echo "ERROR: falta psql." >&2; exit 1; }
command -v openssl >/dev/null 2>&1 || { echo "ERROR: falta openssl." >&2; exit 1; }
command -v htpasswd >/dev/null 2>&1 || {
  echo "ERROR: falta htpasswd (apache2-utils/httpd-tools) para BCrypt costo 12." >&2
  exit 1
}

activation_token="$(openssl rand -hex 32)"
activation_hash="$(printf '%s' "$activation_token" | openssl dgst -sha256 -r | awk '{print $1}')"
disabled_password="$(openssl rand -hex 48)"
disabled_hash="$(printf '%s\n' "$disabled_password" | htpasswd -niBC 12 '' | sed 's/^://' | tr -d '\n')"
unset disabled_password

if [[ ! "$activation_hash" =~ ^[0-9a-f]{64}$ ]]; then
  echo "ERROR: no se pudo producir SHA-256 de activacion." >&2
  exit 1
fi
if [[ ! "$disabled_hash" =~ ^\$2[aby]\$12\$[./A-Za-z0-9]{53}$ ]]; then
  echo "ERROR: no se pudo producir BCrypt costo 12." >&2
  exit 1
fi

psql -X -v ON_ERROR_STOP=1 \
  --set=bootstrap_username="$SAGAB_BOOTSTRAP_USERNAME" \
  --set=bootstrap_email="$SAGAB_BOOTSTRAP_EMAIL" \
  --set=bootstrap_nombres="$SAGAB_BOOTSTRAP_NOMBRES" \
  --set=bootstrap_apellidos="$SAGAB_BOOTSTRAP_APELLIDOS" \
  --set=disabled_password_hash="$disabled_hash" \
  --set=activation_token_hash="$activation_hash" \
  --set=activation_minutes="$SAGAB_BOOTSTRAP_ACTIVATION_MINUTES" \
  --file="$SQL_FILE"

unset disabled_hash activation_hash

echo ""
echo "TOKEN DE ACTIVACION (se muestra una sola vez):"
echo "$activation_token"
echo ""
echo "Entréguelo por un canal separado y complete la activacion antes de que expire."
unset activation_token
