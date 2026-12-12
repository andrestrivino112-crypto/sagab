#!/bin/sh
set -eu

read_required_secret() {
    secret_path="$1"
    variable_name="$2"
    if [ ! -r "$secret_path" ] || [ ! -s "$secret_path" ]; then
        echo "ERROR: secreto obligatorio ausente o vacío: $secret_path" >&2
        exit 1
    fi
    secret_value="$(cat "$secret_path")"
    export "$variable_name=$secret_value"
    unset secret_value
}

case "${1:-}" in
    database)
        read_required_secret /run/secrets/sagab_postgres_password POSTGRES_PASSWORD
        read_required_secret /run/secrets/sagab_db_password SAGAB_DB_APP_PASSWORD
        exec docker-entrypoint.sh postgres
        ;;
    backend)
        read_required_secret /run/secrets/sagab_db_password SAGAB_DB_PASSWORD
        read_required_secret /run/secrets/sagab_jwt_secret SAGAB_JWT_SECRET
        read_required_secret /run/secrets/sagab_download_signing_secret SAGAB_DOWNLOAD_SIGNING_SECRET
        read_required_secret /run/secrets/sagab_s3_access_key SAGAB_S3_ACCESS_KEY
        read_required_secret /run/secrets/sagab_s3_secret_key SAGAB_S3_SECRET_KEY
        read_required_secret /run/secrets/sagab_smtp_password SAGAB_SMTP_PASS
        if [ "${SAGAB_OCR_ENABLED:-false}" = "true" ]; then
            read_required_secret /run/secrets/sagab_ocr_api_token SAGAB_OCR_API_TOKEN
        fi
        exec java -jar /app/app.war
        ;;
    *)
        echo "ERROR: modo de entrypoint no reconocido" >&2
        exit 64
        ;;
esac
