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

for command_name in docker curl awk cmp stat sha256sum tr; do
    command -v "$command_name" >/dev/null 2>&1 || {
        echo "ERROR: falta el comando $command_name" >&2
        exit 1
    }
done

docker info >/dev/null 2>&1 || {
    echo "ERROR: Docker Engine no está disponible para este usuario" >&2
    exit 1
}

check_private_mode() {
    checked_file="$1"
    checked_label="$2"
    checked_mode="$(stat -c '%a' "$checked_file")"
    case "$checked_mode" in
        400|600) ;;
        *)
            echo "ERROR: $checked_label debe tener modo 0400 o 0600; actual: $checked_mode" >&2
            exit 1
            ;;
    esac
}

check_private_mode "$PRODUCTION_ENV_FILE" "el archivo de entorno"

required_values="
SAGAB_BACKEND_IMAGE
SAGAB_FRONTEND_IMAGE
SAGAB_POSTGRES_PASSWORD_FILE
SAGAB_DB_PASSWORD_FILE
SAGAB_MIGRATOR_PASSWORD_FILE
SAGAB_JWT_SECRET_FILE
SAGAB_DOWNLOAD_SIGNING_SECRET_FILE
SAGAB_S3_ENDPOINT
SAGAB_S3_BUCKET
SAGAB_S3_ACCESS_KEY_FILE
SAGAB_S3_SECRET_KEY_FILE
SAGAB_SMTP_PASSWORD_FILE
SAGAB_CORS
SAGAB_PUBLIC_URL
SAGAB_INSTITUTION_NAME
SAGAB_INSTITUTION_SHORT
SAGAB_STUDENT_EMAIL_DOMAIN
SAGAB_SMTP_HOST
SAGAB_SMTP_PORT
SAGAB_SMTP_USER
SAGAB_JWT_ACCESS_MINUTES
"

for variable_name in $required_values; do
    variable_value="$(env_value "$variable_name")"
    if [ -z "$variable_value" ]; then
        echo "ERROR: falta $variable_name en $PRODUCTION_ENV_FILE" >&2
        exit 1
    fi
done

reject_placeholder() {
    placeholder_label="$1"
    placeholder_value="$2"
    placeholder_lower="$(printf '%s' "$placeholder_value" | tr '[:upper:]' '[:lower:]')"
    case "$placeholder_lower" in
        *ejemplo*|*example*|*bellini*|*localhost*|*trycloudflare*|*reemplazar*|*organizacion*|*cuenta.r2*)
            echo "ERROR: $placeholder_label conserva un valor de ejemplo/desarrollo" >&2
            exit 1
            ;;
    esac
}

check_https_origin() {
    origin_label="$1"
    origin_value="$2"
    case "$origin_value" in
        https://*) ;;
        *) echo "ERROR: $origin_label debe usar HTTPS" >&2; exit 1 ;;
    esac
    origin_host="${origin_value#https://}"
    case "$origin_host" in
        ""|*/*|*\?*|*\#*|*@*|*[!A-Za-z0-9.:-]*)
            echo "ERROR: $origin_label debe ser un origen exacto, sin ruta, credenciales ni parámetros" >&2
            exit 1
            ;;
    esac
    reject_placeholder "$origin_label" "$origin_value"
}

check_integer_range() {
    integer_label="$1"
    integer_value="$2"
    integer_min="$3"
    integer_max="$4"
    case "$integer_value" in
        ""|*[!0-9]*)
            echo "ERROR: $integer_label debe ser un entero" >&2
            exit 1
            ;;
    esac
    if [ "$integer_value" -lt "$integer_min" ] || [ "$integer_value" -gt "$integer_max" ]; then
        echo "ERROR: $integer_label debe estar entre $integer_min y $integer_max" >&2
        exit 1
    fi
}

for image_variable in SAGAB_BACKEND_IMAGE SAGAB_FRONTEND_IMAGE; do
    image_value="$(env_value "$image_variable")"
    reject_placeholder "$image_variable" "$image_value"
    case "$image_value" in
        *@sha256:*) ;;
        *)
            echo "ERROR: $image_variable debe usar un digest OCI @sha256 inmutable" >&2
            exit 1
            ;;
    esac
    image_repository="${image_value%@sha256:*}"
    image_digest="${image_value##*@sha256:}"
    if [ -z "$image_repository" ] || [ "${#image_digest}" -ne 64 ]; then
        echo "ERROR: $image_variable contiene un digest SHA-256 inválido" >&2
        exit 1
    fi
    case "$image_digest" in
        *[!0-9a-f]*)
            echo "ERROR: $image_variable contiene un digest SHA-256 inválido" >&2
            exit 1
            ;;
    esac
done

cors_origin="$(env_value SAGAB_CORS)"
public_origin="$(env_value SAGAB_PUBLIC_URL)"
check_https_origin SAGAB_CORS "$cors_origin"
check_https_origin SAGAB_PUBLIC_URL "$public_origin"
[ "$cors_origin" = "$public_origin" ] || {
    echo "ERROR: SAGAB_CORS y SAGAB_PUBLIC_URL deben ser el mismo origen público" >&2
    exit 1
}

s3_endpoint="$(env_value SAGAB_S3_ENDPOINT)"
case "$s3_endpoint" in
    https://*) ;;
    *) echo "ERROR: SAGAB_S3_ENDPOINT debe usar HTTPS" >&2; exit 1 ;;
esac
reject_placeholder SAGAB_S3_ENDPOINT "$s3_endpoint"
reject_placeholder SAGAB_S3_BUCKET "$(env_value SAGAB_S3_BUCKET)"

public_api_url="$(env_value SAGAB_PUBLIC_API_URL)"
if [ -n "$public_api_url" ]; then
    case "$public_api_url" in
        https://*) ;;
        *) echo "ERROR: SAGAB_PUBLIC_API_URL debe usar HTTPS cuando se define" >&2; exit 1 ;;
    esac
    reject_placeholder SAGAB_PUBLIC_API_URL "$public_api_url"
fi

institution_name="$(env_value SAGAB_INSTITUTION_NAME)"
institution_short="$(env_value SAGAB_INSTITUTION_SHORT)"
reject_placeholder SAGAB_INSTITUTION_NAME "$institution_name"
reject_placeholder SAGAB_INSTITUTION_SHORT "$institution_short"
[ "${#institution_name}" -ge 3 ] && [ "${#institution_name}" -le 120 ] || {
    echo "ERROR: SAGAB_INSTITUTION_NAME debe tener entre 3 y 120 caracteres" >&2
    exit 1
}
[ "${#institution_short}" -ge 2 ] && [ "${#institution_short}" -le 40 ] || {
    echo "ERROR: SAGAB_INSTITUTION_SHORT debe tener entre 2 y 40 caracteres" >&2
    exit 1
}

student_domain="$(env_value SAGAB_STUDENT_EMAIL_DOMAIN)"
reject_placeholder SAGAB_STUDENT_EMAIL_DOMAIN "$student_domain"
printf '%s\n' "$student_domain" | awk '
    BEGIN { FS="."; ok=1 }
    length($0) > 253 || NF < 2 { ok=0 }
    {
        for (i=1; i<=NF; i++) {
            if (length($i) < 1 || length($i) > 63 ||
                $i !~ /^[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?$/) ok=0
        }
        if (length($NF) < 2 || $NF !~ /^[A-Za-z]/) ok=0
    }
    END { exit(ok ? 0 : 1) }
' || { echo "ERROR: SAGAB_STUDENT_EMAIL_DOMAIN no es un dominio válido" >&2; exit 1; }

smtp_host="$(env_value SAGAB_SMTP_HOST)"
smtp_user="$(env_value SAGAB_SMTP_USER)"
reject_placeholder SAGAB_SMTP_HOST "$smtp_host"
reject_placeholder SAGAB_SMTP_USER "$smtp_user"
printf '%s\n' "$smtp_user" | awk '
    $0 ~ /^[^@[:space:]]+@[^@[:space:]]+\.[^@[:space:]]+$/ { ok=1 }
    END { exit(ok ? 0 : 1) }
' || { echo "ERROR: SAGAB_SMTP_USER debe ser un correo real" >&2; exit 1; }
check_integer_range SAGAB_SMTP_PORT "$(env_value SAGAB_SMTP_PORT)" 1 65535
check_integer_range SAGAB_JWT_ACCESS_MINUTES "$(env_value SAGAB_JWT_ACCESS_MINUTES)" 5 480

secret_variables="
SAGAB_POSTGRES_PASSWORD_FILE
SAGAB_DB_PASSWORD_FILE
SAGAB_MIGRATOR_PASSWORD_FILE
SAGAB_JWT_SECRET_FILE
SAGAB_DOWNLOAD_SIGNING_SECRET_FILE
SAGAB_S3_ACCESS_KEY_FILE
SAGAB_S3_SECRET_KEY_FILE
SAGAB_SMTP_PASSWORD_FILE
"

for secret_variable in $secret_variables; do
    secret_path="$(env_value "$secret_variable")"
    case "$secret_path" in
        /*) ;;
        *) echo "ERROR: $secret_variable debe ser una ruta absoluta" >&2; exit 1 ;;
    esac
    if [ ! -f "$secret_path" ]; then
        echo "ERROR: no existe el archivo indicado por $secret_variable" >&2
        exit 1
    fi
    check_private_mode "$secret_path" "$secret_variable"
done

for required_secret in \
    SAGAB_POSTGRES_PASSWORD_FILE SAGAB_DB_PASSWORD_FILE SAGAB_MIGRATOR_PASSWORD_FILE SAGAB_JWT_SECRET_FILE \
    SAGAB_DOWNLOAD_SIGNING_SECRET_FILE SAGAB_S3_ACCESS_KEY_FILE SAGAB_S3_SECRET_KEY_FILE \
    SAGAB_SMTP_PASSWORD_FILE; do
    secret_path="$(env_value "$required_secret")"
    if [ ! -s "$secret_path" ]; then
        echo "ERROR: el secreto $required_secret está vacío" >&2
        exit 1
    fi
done

postgres_length="$(wc -c < "$(env_value SAGAB_POSTGRES_PASSWORD_FILE)" | tr -d ' ')"
database_length="$(wc -c < "$(env_value SAGAB_DB_PASSWORD_FILE)" | tr -d ' ')"
migrator_length="$(wc -c < "$(env_value SAGAB_MIGRATOR_PASSWORD_FILE)" | tr -d ' ')"
jwt_length="$(wc -c < "$(env_value SAGAB_JWT_SECRET_FILE)" | tr -d ' ')"
download_length="$(wc -c < "$(env_value SAGAB_DOWNLOAD_SIGNING_SECRET_FILE)" | tr -d ' ')"
[ "$postgres_length" -ge 24 ] || { echo "ERROR: contraseña postgres menor a 24 caracteres" >&2; exit 1; }
[ "$database_length" -ge 24 ] || { echo "ERROR: contraseña sagab_app menor a 24 caracteres" >&2; exit 1; }
[ "$migrator_length" -ge 24 ] || { echo "ERROR: contraseña sagab_migrator menor a 24 caracteres" >&2; exit 1; }
[ "$jwt_length" -ge 43 ] || { echo "ERROR: secreto JWT insuficiente; genere al menos 32 bytes aleatorios" >&2; exit 1; }
[ "$download_length" -ge 43 ] || { echo "ERROR: secreto de firma de descargas insuficiente; genere al menos 32 bytes aleatorios" >&2; exit 1; }

if cmp -s "$(env_value SAGAB_POSTGRES_PASSWORD_FILE)" "$(env_value SAGAB_DB_PASSWORD_FILE)"; then
    echo "ERROR: las contraseñas de postgres y sagab_app deben ser distintas" >&2
    exit 1
fi
if cmp -s "$(env_value SAGAB_MIGRATOR_PASSWORD_FILE)" "$(env_value SAGAB_POSTGRES_PASSWORD_FILE)" \
    || cmp -s "$(env_value SAGAB_MIGRATOR_PASSWORD_FILE)" "$(env_value SAGAB_DB_PASSWORD_FILE)"; then
    echo "ERROR: sagab_migrator debe usar una contraseña distinta a postgres y sagab_app" >&2
    exit 1
fi
if cmp -s "$(env_value SAGAB_JWT_SECRET_FILE)" "$(env_value SAGAB_DOWNLOAD_SIGNING_SECRET_FILE)"; then
    echo "ERROR: JWT y firma de descargas deben usar secretos distintos" >&2
    exit 1
fi

profiles="$(env_value COMPOSE_PROFILES)"
case ",$profiles," in
    *,cloudflare,*)
        tunnel_path="$(env_value SAGAB_CLOUDFLARE_TUNNEL_TOKEN_FILE)"
        if [ -z "$tunnel_path" ] || [ ! -s "$tunnel_path" ]; then
            echo "ERROR: el perfil cloudflare exige SAGAB_CLOUDFLARE_TUNNEL_TOKEN_FILE no vacío" >&2
            exit 1
        fi
        check_private_mode "$tunnel_path" "el token de Cloudflare Tunnel"
        ;;
esac

compose_cmd config --quiet
echo "Preflight de producción: OK"
