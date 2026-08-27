#!/bin/sh
set -eu

postgres_secret=/run/secrets/sagab_postgres_password
migrator_secret=/run/secrets/sagab_migrator_password
for secret_path in "$postgres_secret" "$migrator_secret"; do
    if [ ! -r "$secret_path" ] || [ ! -s "$secret_path" ]; then
        echo "ERROR: secreto obligatorio ausente o vacío: $secret_path" >&2
        exit 1
    fi
done

PGPASSWORD="$(cat "$postgres_secret")"
SAGAB_MIGRATOR_PASSWORD="$(cat "$migrator_secret")"
export PGPASSWORD SAGAB_MIGRATOR_PASSWORD

# \getenv evita pasar la clave del migrador por argv o escribirla en disco.
printf '%s\n' \
    '\getenv migrator_password SAGAB_MIGRATOR_PASSWORD' \
    '\i /opt/sagab/provision-roles.sql' \
    | exec psql -X -v ON_ERROR_STOP=1 -h database -U postgres -d sagab
