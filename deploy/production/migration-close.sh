#!/bin/sh
set -eu

secret_path=/run/secrets/sagab_postgres_password
if [ ! -r "$secret_path" ] || [ ! -s "$secret_path" ]; then
    echo "ERROR: secreto PostgreSQL ausente o vacío al cerrar la ventana Flyway" >&2
    exit 1
fi

PGPASSWORD="$(cat "$secret_path")"
export PGPASSWORD

exec psql -X -v ON_ERROR_STOP=1 -h database -U postgres -d sagab \
    -f /opt/sagab/disable-migrator.sql
