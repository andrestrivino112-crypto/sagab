#!/usr/bin/env bash
set -euo pipefail

DB_NAME="sagab"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
: "${SAGAB_DB_PASSWORD:?Defina SAGAB_DB_PASSWORD con un secreto aleatorio antes de inicializar}"
SAGAB_INCLUDE_LEGACY_CATALOG="${SAGAB_INCLUDE_LEGACY_CATALOG:-true}"

case "$SAGAB_INCLUDE_LEGACY_CATALOG" in
  true|false) ;;
  *)
    echo "ERROR: SAGAB_INCLUDE_LEGACY_CATALOG debe ser true o false." >&2
    exit 64
    ;;
esac

command -v psql >/dev/null 2>&1 || {
  echo "ERROR: psql no está instalado o no está en PATH." >&2
  exit 1
}

if ! psql -lqt | cut -d'|' -f1 | grep -qw "$DB_NAME"; then
  echo "Creando base de datos '$DB_NAME'..."
  createdb "$DB_NAME"
else
  echo "ERROR: la base '$DB_NAME' ya existe; este inicializador solo admite una base nueva." >&2
  echo "Use Flyway para actualizar o el runbook de restore para recuperar; no reejecute el legado." >&2
  exit 1
fi

# Orden real de ejecución (verificado contra una base de datos limpia): NO es el orden
# numérico literal. 09_estudiante_usuario.sql debe correr antes que 07_usuario_username.sql
# pese a que 09 se numeró después — 09 solo depende de 01-04/06, no de 07/08. Todos los
# scripts de este bloque son estructurales (tablas, triggers, funciones), salvo 31, que crea
# las cuentas SUPER_ADMIN iniciales, y 32, que crea el catálogo académico mínimo. El catálogo
# debe preceder a 18 para que ese script pueda sembrar los rubros del período activo.
echo "Ejecutando scripts de esquema, roles, módulos y cuentas SUPER_ADMIN iniciales..."
for script in \
  01_schema.sql 02_indices.sql 03_auditoria.sql 04_roles_bd.sql \
  06_matricula_campos.sql 09_estudiante_usuario.sql \
  12_indice_check_pagos.sql 13_particion_auditoria_automatica.sql \
  14_notificaciones.sql 15_deberes.sql 16_pagos_transferencia.sql \
  17_pago_asunto.sql 32_catalogo_academico_2025_2026.sql \
  18_rubros_motivos_pago.sql 19_tarea_parcial.sql \
  20_recursos_academicos.sql 21_entrega_tarea_nota.sql 22_audit_notificacion.sql \
  23_indice_asistencia_dashboard.sql 25_notificacion_generica.sql \
  26_recursos_clase_semanal.sql 27_tarea_puntaje_adjuntos.sql \
  28_calendario_institucional.sql 29_seguimiento_dece.sql \
  30_reparar_rol_estudiante.sql 31_super_admin_gestion_cuentas.sql \
  33_solicitudes_cambio_nota.sql 34_notificacion_calendario.sql \
  35_matricula_representante_sin_cuenta.sql \
  36_eliminacion_segura_cuentas.sql; do
  case "$script" in
    32_catalogo_academico_2025_2026.sql|18_rubros_motivos_pago.sql)
      if [[ "$SAGAB_INCLUDE_LEGACY_CATALOG" == "false" ]]; then
        echo "  -> se omite $script (onboarding comercial obligatorio)"
        continue
      fi
      ;;
  esac
  echo "  -> $script"
  # -X evita que un .psqlrc local altere la ejecución; ON_ERROR_STOP impide que un error SQL
  # deje una base parcialmente migrada mientras el script continúa aparentando éxito.
  psql -X -v ON_ERROR_STOP=1 -d "$DB_NAME" -f "$SCRIPT_DIR/$script"
done

psql -X -v ON_ERROR_STOP=1 -d "$DB_NAME" --set=app_password="$SAGAB_DB_PASSWORD" <<'SQL'
ALTER ROLE sagab_app PASSWORD :'app_password';
SQL

echo ""
echo "Legado SAGAB v36 inicializado (30 scripts). TODAVIA NO ARRANQUE EL BACKEND."
echo "Aprovisione roles, registre el baseline 36 y aplique Flyway V37-V41 según:"
echo "  docs/runbook-base-datos-produccion.md"
echo ""
echo "Los siguientes archivos quedan fuera del flujo comercial y requieren decisión explícita,"
echo "en este orden si los ejecutas, porque contienen datos de prueba o cuentas de personas reales:"
echo ""
echo "  Solo desarrollo (datos ficticios, NO producción):"
echo "    psql -d $DB_NAME -f $SCRIPT_DIR/05_datos_prueba.sql"
echo "    psql -d $DB_NAME -f $SCRIPT_DIR/11_fix_usernames_demo.sql   # repara username de las cuentas de 05"
echo "    psql -d $DB_NAME -f $SCRIPT_DIR/08_usuario_aaron.sql        # representante de prueba adicional"
echo "    psql -d $DB_NAME -f $SCRIPT_DIR/24_usuario_dece_demo.sql    # cuenta DECE de prueba (rol sin cuenta demo previa)"
echo ""
echo "  Cuentas de personal reales (ejecutar manualmente una sola vez, credenciales reales embebidas):"
echo "    psql -d $DB_NAME -f $SCRIPT_DIR/07_usuario_username.sql"
echo "    psql -d $DB_NAME -f $SCRIPT_DIR/10_asignacion_saida_historia.sql   # requiere 07 (crea a Saida)"
echo ""
echo "Asegúrate de definir las variables de entorno antes de arrancar el backend:"
echo "  export SAGAB_DB_USER=sagab_app"
echo "  export SAGAB_DB_PASSWORD='<el mismo secreto usado al ejecutar este instalador>'"
echo "  export SAGAB_JWT_SECRET=\"\$(openssl rand -base64 48)\""
echo ""
echo "Luego ejecuta desde backend: mvn spring-boot:run"
