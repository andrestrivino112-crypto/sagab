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

: "${SAGAB_ONBOARDING_PERIOD_NAME:?Exporte SAGAB_ONBOARDING_PERIOD_NAME}"
: "${SAGAB_ONBOARDING_ACADEMIC_YEAR:?Exporte SAGAB_ONBOARDING_ACADEMIC_YEAR}"
: "${SAGAB_ONBOARDING_START_DATE:?Exporte SAGAB_ONBOARDING_START_DATE}"
: "${SAGAB_ONBOARDING_END_DATE:?Exporte SAGAB_ONBOARDING_END_DATE}"
: "${SAGAB_ONBOARDING_PARALLELS_JSON:?Exporte SAGAB_ONBOARDING_PARALLELS_JSON}"
: "${SAGAB_ONBOARDING_SUBJECTS_JSON:?Exporte SAGAB_ONBOARDING_SUBJECTS_JSON}"
: "${SAGAB_ONBOARDING_FEES_JSON:?Exporte SAGAB_ONBOARDING_FEES_JSON}"

onboarding_text="${SAGAB_ONBOARDING_PERIOD_NAME}${SAGAB_ONBOARDING_PARALLELS_JSON}${SAGAB_ONBOARDING_SUBJECTS_JSON}${SAGAB_ONBOARDING_FEES_JSON}"
onboarding_lower="$(printf '%s' "$onboarding_text" | tr '[:upper:]' '[:lower:]')"
case "$onboarding_lower" in
    *ejemplo*|*example*|*bellini*|*reemplazar*)
        echo "ERROR: el onboarding conserva valores de ejemplo/desarrollo" >&2
        exit 1
        ;;
esac
unset onboarding_text onboarding_lower

"$SCRIPT_DIR/preflight.sh" "$PRODUCTION_ENV_FILE"
compose_cmd up -d --wait --wait-timeout 180 database

SAGAB_PSQL_PERIOD_NAME="$SAGAB_ONBOARDING_PERIOD_NAME"
SAGAB_PSQL_ACADEMIC_YEAR="$SAGAB_ONBOARDING_ACADEMIC_YEAR"
SAGAB_PSQL_START_DATE="$SAGAB_ONBOARDING_START_DATE"
SAGAB_PSQL_END_DATE="$SAGAB_ONBOARDING_END_DATE"
SAGAB_PSQL_PARALLELS_JSON="$SAGAB_ONBOARDING_PARALLELS_JSON"
SAGAB_PSQL_SUBJECTS_JSON="$SAGAB_ONBOARDING_SUBJECTS_JSON"
SAGAB_PSQL_FEES_JSON="$SAGAB_ONBOARDING_FEES_JSON"
export SAGAB_PSQL_PERIOD_NAME SAGAB_PSQL_ACADEMIC_YEAR SAGAB_PSQL_START_DATE SAGAB_PSQL_END_DATE
export SAGAB_PSQL_PARALLELS_JSON SAGAB_PSQL_SUBJECTS_JSON SAGAB_PSQL_FEES_JSON

# Solo los nombres de las variables aparecen en argv; psql recibe los valores
# por el entorno efímero y los convierte en variables con \getenv.
{
    printf '%s\n' \
        '\getenv period_name SAGAB_PSQL_PERIOD_NAME' \
        '\getenv academic_year SAGAB_PSQL_ACADEMIC_YEAR' \
        '\getenv start_date SAGAB_PSQL_START_DATE' \
        '\getenv end_date SAGAB_PSQL_END_DATE' \
        '\getenv parallels_json SAGAB_PSQL_PARALLELS_JSON' \
        '\getenv subjects_json SAGAB_PSQL_SUBJECTS_JSON' \
        '\getenv fees_json SAGAB_PSQL_FEES_JSON'
    cat "$ROOT_DIR/deploy/database/onboard-institution.sql"
} | compose_cmd exec -T \
    -e SAGAB_PSQL_PERIOD_NAME -e SAGAB_PSQL_ACADEMIC_YEAR \
    -e SAGAB_PSQL_START_DATE -e SAGAB_PSQL_END_DATE \
    -e SAGAB_PSQL_PARALLELS_JSON -e SAGAB_PSQL_SUBJECTS_JSON -e SAGAB_PSQL_FEES_JSON \
    database sh -c '
        export PGPASSWORD="$(cat /run/secrets/sagab_postgres_password)"
        exec psql -X -v ON_ERROR_STOP=1 -h 127.0.0.1 -U postgres -d sagab
    '

unset SAGAB_PSQL_PERIOD_NAME SAGAB_PSQL_ACADEMIC_YEAR SAGAB_PSQL_START_DATE SAGAB_PSQL_END_DATE
unset SAGAB_PSQL_PARALLELS_JSON SAGAB_PSQL_SUBJECTS_JSON SAGAB_PSQL_FEES_JSON

echo "Onboarding académico/financiero completado. Falta validar o crear el SUPER_ADMIN propio."
