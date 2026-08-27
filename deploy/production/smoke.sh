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

frontend_port="$(env_value SAGAB_FRONTEND_PORT)"
frontend_port="${frontend_port:-8088}"
base_url="http://127.0.0.1:$frontend_port"

attempt=0
until [ "$attempt" -ge 40 ]; do
    if [ "$(curl --silent --output /dev/null --write-out '%{http_code}' --max-time 3 "$base_url/healthz" || true)" = "200" ]; then
        break
    fi
    attempt=$((attempt + 1))
    sleep 3
done
[ "$attempt" -lt 40 ] || { echo "ERROR: frontend no quedó saludable" >&2; exit 1; }

health_body="$(curl --fail --silent --show-error "$base_url/healthz")"
[ "$health_body" = "healthy" ] || { echo "ERROR: respuesta inesperada de /healthz" >&2; exit 1; }

headers_file="$(mktemp)"
body_file="$(mktemp)"
trap 'rm -f "$headers_file" "$body_file"' EXIT HUP INT TERM

curl --silent --show-error --dump-header "$headers_file" --output /dev/null "$base_url/"
for header_name in content-security-policy x-content-type-options x-frame-options strict-transport-security x-request-id; do
    grep -qi "^$header_name:" "$headers_file" || {
        echo "ERROR: falta la cabecera $header_name" >&2
        exit 1
    }
done

me_status="$(curl --silent --output /dev/null --write-out '%{http_code}' --max-time 5 "$base_url/api/auth/me")"
[ "$me_status" = "401" ] || { echo "ERROR: /api/auth/me devolvió $me_status; se esperaba 401" >&2; exit 1; }

login_status="$(curl --silent --show-error --output "$body_file" --write-out '%{http_code}' \
    --request POST --header 'Content-Type: application/json' \
    --data '{"usuario":"smoke-usuario-inexistente","password":"smoke-clave-invalida"}' \
    "$base_url/api/auth/login")"
[ "$login_status" = "401" ] || { echo "ERROR: login negativo devolvió $login_status" >&2; exit 1; }
grep -qi 'Credenciales inválidas' "$body_file" || {
    echo "ERROR: el login negativo no devolvió el mensaje genérico esperado" >&2
    exit 1
}

for service_name in database backend frontend; do
    container_id="$(compose_cmd ps -q "$service_name")"
    [ -n "$container_id" ] || { echo "ERROR: $service_name no tiene contenedor" >&2; exit 1; }
    health_status="$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}missing{{end}}' "$container_id")"
    [ "$health_status" = "healthy" ] || {
        echo "ERROR: $service_name está en estado $health_status" >&2
        exit 1
    }
done

compose_cmd run --rm --no-deps onboarding-check

database_state="$(compose_cmd exec -T database psql -X -A -t -q -U postgres -d sagab <<'SQL'
SELECT CASE WHEN
    to_regclass('sagab.flyway_schema_history') IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM sagab.flyway_schema_history WHERE NOT success)
    AND EXISTS (SELECT 1 FROM sagab.flyway_schema_history WHERE version = '41' AND success)
    AND EXISTS (
        SELECT 1 FROM pg_roles
         WHERE rolname = 'sagab_migrator' AND NOT rolcanlogin
    )
THEN 'ready' ELSE 'invalid' END;
SQL
)"
[ "$database_state" = "ready" ] || {
    echo "ERROR: historial Flyway incompleto o sagab_migrator quedó habilitado" >&2
    exit 1
}

if compose_cmd port backend 8080 2>/dev/null | grep -q .; then
    echo "ERROR: backend tiene un puerto publicado" >&2
    exit 1
fi
if compose_cmd port database 5432 2>/dev/null | grep -q .; then
    echo "ERROR: database tiene un puerto publicado" >&2
    exit 1
fi

echo "Smoke test de producción: OK ($base_url)"
