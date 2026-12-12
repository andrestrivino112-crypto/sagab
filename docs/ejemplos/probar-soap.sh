#!/bin/sh
# Inicia sesión y envía el mensaje SOAP de ejemplo.
# Uso: sh docs/ejemplos/probar-soap.sh <usuario> [url] [archivo.xml]
set -eu
usuario="${1:?Uso: sh docs/ejemplos/probar-soap.sh <usuario> [url] [archivo.xml]}"
url="${2:-http://localhost:8088}"
xml="${3:-$(dirname "$0")/importar-matriculas.soap.xml}"

printf 'Clave: ' >&2
stty -echo 2>/dev/null || true
read -r clave
stty echo 2>/dev/null || true
printf '\n' >&2

token=$(SAGAB_U="$usuario" SAGAB_C="$clave" python3 -c \
  'import json,os;print(json.dumps({"usuario":os.environ["SAGAB_U"],"password":os.environ["SAGAB_C"]}))' \
  | curl -sS -H 'Content-Type: application/json' --data-binary @- "$url/api/auth/login" \
  | python3 -c 'import json,sys;d=json.load(sys.stdin);sys.exit(d.get("mensaje","Sin token")) if "accessToken" not in d else print(d["accessToken"])')

curl -sS -w '\n[HTTP %{http_code}]\n' \
  -H "Authorization: Bearer $token" \
  -H 'Content-Type: text/xml; charset=utf-8' \
  --data-binary @"$xml" "$url/api/soap"
