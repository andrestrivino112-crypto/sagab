#!/bin/sh
# Carga un CSV en la base de la DEMOSTRACIÓN (proyecto Compose sagab-csvdemo). Solo para pruebas.
# Uso, desde la raíz del repositorio: sh docs/ejemplos/carga-masiva/cargar.sh archivo.csv
set -eu
csv="${1:?Uso: sh docs/ejemplos/carga-masiva/cargar.sh archivo.csv}"
dir=$(dirname "$0")
raiz=$(cd "$dir/../../.." && pwd)
dc() {
  docker compose -p sagab-csvdemo --project-directory "$raiz" --env-file "$raiz/.env" \
    -f "$raiz/compose.yaml" -f "$raiz/compose.demo.yaml" "$@"
}
esperada='estudianteNombres,estudianteApellidos,estudianteCedula,fechaNacimiento,genero,nivel,seccion,anioLectivo,institucionProcedencia,direccion,telefonoEstudiante,tipoSangre,condicionMedica,representanteNombres,representanteApellidos,representanteCedula,parentesco,representanteEmail,representanteTelefono,contactoEmergencia,documentos'
cabecera=$(head -n 1 "$csv" | sed 's/^\xef\xbb\xbf//' | tr -d '\r"')
case "$cabecera" in
  *\;*) sep=';' ;;
  *) sep=',' ;;
esac
if [ "$(printf '%s' "$cabecera" | tr ';' ',')" != "$esperada" ]; then
  echo "La cabecera no coincide. Debe ser: $esperada" >&2
  exit 1
fi
dc cp "$csv" database:/tmp/carga.csv
dc exec -T database psql -q -U postgres -d sagab -v sep="$sep" < "$dir/cargar.sql"
