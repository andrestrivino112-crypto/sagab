#!/bin/sh
# docker compose de la demostración completa (DBeaver + carga masiva SOAP).
# Uso: sh docs/ejemplos/carga-masiva/demo.sh up -d --build   |   ps   |   logs backend   |   down -v
raiz=$(cd "$(dirname "$0")/../../.." && pwd)
export SAGAB_CORS=http://localhost:8188 SAGAB_PUBLIC_URL=http://localhost:8188 SAGAB_INVITATION_DELIVERY=ADMIN_LINK
exec docker compose -p sagab-csvdemo --project-directory "$raiz" --env-file "$raiz/.env" \
  -f "$raiz/compose.yaml" -f "$raiz/compose.demo.yaml" \
  -f "$raiz/docs/ejemplos/carga-masiva/compose.dbeaver.yaml" \
  -f "$raiz/docs/ejemplos/carga-masiva/compose.carga-soap.yaml" "$@"
