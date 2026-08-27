#!/bin/sh
set -eu

. "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/lib.sh"

PRODUCTION_ENV_FILE="${1:-${SAGAB_PRODUCTION_ENV_FILE:-}}"
if [ -z "$PRODUCTION_ENV_FILE" ] || [ ! -f "$PRODUCTION_ENV_FILE" ]; then
    echo "Uso: SAGAB_ACCEPTANCE_ADMIN_USERNAME=usuario $0 /ruta/segura/production.env" >&2
    exit 64
fi
PRODUCTION_ENV_FILE="$(CDPATH= cd -- "$(dirname -- "$PRODUCTION_ENV_FILE")" && pwd)/$(basename -- "$PRODUCTION_ENV_FILE")"
export PRODUCTION_ENV_FILE

: "${SAGAB_ACCEPTANCE_ADMIN_USERNAME:?Exporte SAGAB_ACCEPTANCE_ADMIN_USERNAME con el bootstrap activado}"
case "$SAGAB_ACCEPTANCE_ADMIN_USERNAME" in
    ""|?|??|*[!A-Za-z0-9._-]*)
        echo "ERROR: SAGAB_ACCEPTANCE_ADMIN_USERNAME es inválido" >&2
        exit 1
        ;;
esac

"$SCRIPT_DIR/preflight.sh" "$PRODUCTION_ENV_FILE"
"$SCRIPT_DIR/smoke.sh" "$PRODUCTION_ENV_FILE"

activation_state="$(compose_cmd exec -T database psql -X -A -t -q -v ON_ERROR_STOP=1 \
    -U postgres -d sagab --set=acceptance_username="$SAGAB_ACCEPTANCE_ADMIN_USERNAME" <<'SQL'
SELECT CASE WHEN
    EXISTS (
        SELECT 1
          FROM sagab.usuario u
          JOIN sagab.usuario_rol ur ON ur.id_usuario = u.id_usuario
          JOIN sagab.rol r ON r.id_rol = ur.id_rol
         WHERE lower(u.username) = lower(:'acceptance_username')
           AND r.codigo = 'SUPER_ADMIN'
           AND u.estado = 'ACTIVO'
           AND u.eliminada_en IS NULL
           AND NOT u.debe_cambiar_clave
    )
    AND EXISTS (
        SELECT 1
          FROM sagab.token_credencial tc
          JOIN sagab.usuario u ON u.id_usuario = tc.id_usuario
         WHERE lower(u.username) = lower(:'acceptance_username')
           AND tc.tipo = 'ACTIVACION'
           AND tc.usado_en IS NOT NULL
           AND tc.revocado_en IS NULL
    )
    AND NOT EXISTS (
        SELECT 1
          FROM sagab.token_credencial tc
          JOIN sagab.usuario u ON u.id_usuario = tc.id_usuario
         WHERE lower(u.username) = lower(:'acceptance_username')
           AND tc.tipo = 'ACTIVACION'
           AND tc.usado_en IS NULL
           AND tc.revocado_en IS NULL
    )
THEN 'accepted' ELSE 'pending' END;
SQL
)"

[ "$activation_state" = "accepted" ] || {
    echo "ERROR: el SUPER_ADMIN indicado aún no completó /activar-cuenta con su token bootstrap" >&2
    exit 1
}

echo "Aceptación comercial: OK (salud, migraciones, onboarding y administrador activado)"
