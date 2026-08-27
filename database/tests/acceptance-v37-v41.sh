#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
POSTGRES_IMAGE="${SAGAB_TEST_POSTGRES_IMAGE:-postgres:17-alpine}"
CONTAINER="sagab-db-acceptance-$$"
TEST_TMP="$(mktemp -d /tmp/sagab-db-acceptance.XXXXXX)"
MIGRATOR_PASSWORD="$(openssl rand -base64 36 | tr -d '\n')"
BACKUP_PASSWORD="$(openssl rand -base64 36 | tr -d '\n')"

cleanup() {
  docker stop "$CONTAINER" >/dev/null 2>&1 || true
  if [[ "$TEST_TMP" == /tmp/sagab-db-acceptance.* && -d "$TEST_TMP" ]]; then
    find "$TEST_TMP" -mindepth 1 -delete
    rmdir "$TEST_TMP"
  fi
}
trap cleanup EXIT INT TERM

command -v docker >/dev/null 2>&1 || { echo "ERROR: falta docker." >&2; exit 1; }
command -v openssl >/dev/null 2>&1 || { echo "ERROR: falta openssl." >&2; exit 1; }
command -v psql >/dev/null 2>&1 || { echo "ERROR: falta psql." >&2; exit 1; }
command -v pg_dump >/dev/null 2>&1 || { echo "ERROR: falta pg_dump." >&2; exit 1; }
command -v pg_restore >/dev/null 2>&1 || { echo "ERROR: falta pg_restore." >&2; exit 1; }
command -v htpasswd >/dev/null 2>&1 || { echo "ERROR: falta htpasswd." >&2; exit 1; }

docker run -d --rm --name "$CONTAINER" \
  --tmpfs /var/lib/postgresql/data:rw,noexec,nosuid,size=768m \
  -p 127.0.0.1::5432 \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=CI-Only-Postgres \
  -e POSTGRES_DB=sagab \
  -e SAGAB_DB_APP_PASSWORD=CI-Only-App \
  -e SAGAB_INCLUDE_LEGACY_CATALOG=false \
  -v "$PROJECT_DIR:/workspace:ro" \
  -v "$PROJECT_DIR/database:/database:ro" \
  -v "$PROJECT_DIR/deploy/docker/init-db.sh:/docker-entrypoint-initdb.d/00-sagab.sh:ro" \
  "$POSTGRES_IMAGE" >/dev/null

for _ in $(seq 1 90); do
  if docker logs "$CONTAINER" 2>&1 | grep -q 'PostgreSQL init process complete' \
     && docker exec "$CONTAINER" pg_isready -U postgres -d sagab >/dev/null 2>&1; then
    break
  fi
  sleep 1
done

if ! docker exec "$CONTAINER" pg_isready -U postgres -d sagab >/dev/null 2>&1; then
  docker logs "$CONTAINER" --tail 200 >&2
  exit 1
fi

HOST_PORT="$(docker port "$CONTAINER" 5432/tcp | awk -F: 'NR == 1 {print $NF}')"
if [[ ! "$HOST_PORT" =~ ^[0-9]+$ ]]; then
  echo "ERROR: no se pudo resolver el puerto PostgreSQL efimero." >&2
  exit 1
fi

docker exec -i "$CONTAINER" psql -X -U postgres -d sagab -v ON_ERROR_STOP=1 \
  --set=migrator_password="$MIGRATOR_PASSWORD" \
  < "$PROJECT_DIR/deploy/database/provision-roles.sql"

docker exec -i "$CONTAINER" psql -X -U sagab_migrator -d sagab -v ON_ERROR_STOP=1 \
  < "$PROJECT_DIR/deploy/database/preflight-v36.sql"

for migration in "$PROJECT_DIR"/database/migrations/V*.sql; do
  docker exec -i "$CONTAINER" psql -X -U sagab_migrator -d sagab \
    -v ON_ERROR_STOP=1 --single-transaction < "$migration"
done

# El CLI de Flyway no se instala en este test SQL aislado. Este fixture crea
# exclusivamente el historial esperado para poder probar el contrato de
# backup/restore; la migracion real de Compose usa Flyway y sus checksums.
docker exec -i "$CONTAINER" psql -X -U sagab_migrator -d sagab -v ON_ERROR_STOP=1 \
  < "$PROJECT_DIR/database/tests/flyway-history-fixture.sql"

docker exec -i "$CONTAINER" psql -X -U sagab_migrator -d sagab -v ON_ERROR_STOP=1 \
  --set=period_name='CI Period' \
  --set=academic_year='2026-2027' \
  --set=start_date='2026-09-01' \
  --set=end_date='2027-06-30' \
  --set=parallels_json='[{"nivel":"CI Nivel","seccion":"A","aforo_maximo":30}]' \
  --set=subjects_json='[{"codigo":"CI01","nombre":"CI Subject","area":"CI"}]' \
  --set=fees_json='[{"tipo":"PENSION","nombre":"CI Fee","valor":100.00}]' \
  < "$PROJECT_DIR/deploy/database/onboard-institution.sql"

docker exec -i "$CONTAINER" psql -X -U postgres -d sagab -v ON_ERROR_STOP=1 \
  < "$PROJECT_DIR/database/tests/V37_V41_contract.sql"

docker exec -i "$CONTAINER" psql -X -U postgres -d sagab -v ON_ERROR_STOP=1 \
  < "$PROJECT_DIR/database/tests/V42_super_admin_permanente.sql"

docker exec -i "$CONTAINER" psql -X -U sagab_migrator -d sagab -v ON_ERROR_STOP=1 \
  < "$PROJECT_DIR/database/tests/payment-concurrency-fixture.sql"

PAGO_A="$(docker exec "$CONTAINER" psql -X -U sagab_migrator -d sagab -At \
  -c "SELECT id_pago FROM sagab.pago WHERE numero_recibo='CI-CONCURRENT-A'")"
PAGO_B="$(docker exec "$CONTAINER" psql -X -U sagab_migrator -d sagab -At \
  -c "SELECT id_pago FROM sagab.pago WHERE numero_recibo='CI-CONCURRENT-B'")"

docker exec "$CONTAINER" psql -X -U sagab_migrator -d sagab -v ON_ERROR_STOP=1 \
  -c "BEGIN; UPDATE sagab.pago SET estado_revision='APROBADO' WHERE id_pago=$PAGO_A; SELECT pg_sleep(3); COMMIT;" \
  >"$TEST_TMP/pago-a.log" 2>&1 &
PID_A=$!

for _ in $(seq 1 40); do
  if docker exec "$CONTAINER" psql -X -U postgres -d sagab -At \
      -c "SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE usename='sagab_migrator' AND query LIKE '%pg_sleep(3)%' AND state='active')" \
      | grep -qx t; then
    break
  fi
  sleep 0.1
done

set +e
docker exec "$CONTAINER" psql -X -U sagab_migrator -d sagab -v ON_ERROR_STOP=1 \
  -c "UPDATE sagab.pago SET estado_revision='APROBADO' WHERE id_pago=$PAGO_B" \
  >"$TEST_TMP/pago-b.log" 2>&1
RC_B=$?
wait "$PID_A"
RC_A=$?
set -e

if [[ "$RC_A" -ne 0 || "$RC_B" -eq 0 ]]; then
  echo "ERROR: la carrera de pagos no produjo exactamente un rechazo." >&2
  sed -n '1,120p' "$TEST_TMP/pago-a.log" >&2
  sed -n '1,120p' "$TEST_TMP/pago-b.log" >&2
  exit 1
fi

TOTAL="$(docker exec "$CONTAINER" psql -X -U postgres -d sagab -At -c \
  "SELECT sum(valor_pagado) FROM sagab.pago WHERE id_obligacion=(SELECT id_obligacion FROM sagab.pago WHERE id_pago=$PAGO_A) AND estado_revision='APROBADO'")"
if [[ "$TOTAL" != "60.00" ]]; then
  echo "ERROR: total concurrente inesperado: $TOTAL" >&2
  exit 1
fi

docker exec "$CONTAINER" psql -X -U sagab_migrator -d sagab -v ON_ERROR_STOP=1 \
  -c "SELECT auditoria.fn_crear_particion_siguiente_mes();" >/dev/null

PARTITIONS="$(docker exec "$CONTAINER" psql -X -U postgres -d sagab -At -c \
  "SELECT count(*) FROM generate_series(0,3) g(i) WHERE to_regclass('auditoria.registro_cambio_' || to_char(date_trunc('month', now()) + make_interval(months => i),'YYYY_MM')) IS NOT NULL")"
if [[ "$PARTITIONS" != "4" ]]; then
  echo "ERROR: scheduler no preparo current..+3." >&2
  exit 1
fi

# Crea un SUPER_ADMIN sintético mediante el mismo bootstrap de producción. La
# contraseña queda deshabilitada y el token solo vive en el directorio efímero.
MIGRATOR_PGPASS="$TEST_TMP/migrator.pgpass"
printf '127.0.0.1:%s:sagab:sagab_migrator:%s\n' \
  "$HOST_PORT" "$MIGRATOR_PASSWORD" > "$MIGRATOR_PGPASS"
chmod 600 "$MIGRATOR_PGPASS"
PGHOST=127.0.0.1 \
PGPORT="$HOST_PORT" \
PGDATABASE=sagab \
PGUSER=sagab_migrator \
PGPASSFILE="$MIGRATOR_PGPASS" \
SAGAB_BOOTSTRAP_USERNAME=ci_restore_admin \
SAGAB_BOOTSTRAP_EMAIL=ci.restore.admin@example.invalid \
SAGAB_BOOTSTRAP_NOMBRES=CI \
SAGAB_BOOTSTRAP_APELLIDOS=Restore \
  bash "$PROJECT_DIR/deploy/database/bootstrap-admin.sh" \
  > "$TEST_TMP/bootstrap.log"

# El backup usa un login nominal de solo lectura, no postgres ni el rol grupo.
docker exec -e SAGAB_TEST_BACKUP_PASSWORD="$BACKUP_PASSWORD" -i "$CONTAINER" \
  psql -X -U postgres -d sagab -v ON_ERROR_STOP=1 <<'SQL'
\getenv backup_password SAGAB_TEST_BACKUP_PASSWORD
SET password_encryption = 'scram-sha-256';
CREATE ROLE sagab_backup_ci LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE
  NOREPLICATION NOBYPASSRLS PASSWORD :'backup_password';
GRANT sagab_backup TO sagab_backup_ci;
SQL

BACKUP_PGPASS="$TEST_TMP/backup.pgpass"
printf '127.0.0.1:%s:sagab:sagab_backup_ci:%s\n' \
  "$HOST_PORT" "$BACKUP_PASSWORD" > "$BACKUP_PGPASS"
chmod 600 "$BACKUP_PGPASS"
mkdir "$TEST_TMP/backups" "$TEST_TMP/storage"
printf '%s\n' 'archivo sintetico para validar storage' > "$TEST_TMP/storage/fixture.txt"

if ! PGHOST=127.0.0.1 \
  PGPORT="$HOST_PORT" \
  PGDATABASE=sagab \
  PGUSER=sagab_backup_ci \
  PGPASSFILE="$BACKUP_PGPASS" \
  SAGAB_BACKUP_DIR="$TEST_TMP/backups" \
  SAGAB_BACKUP_QUIESCED=YES \
  SAGAB_STORAGE_DIR="$TEST_TMP/storage" \
  SAGAB_BACKUP_ALLOW_PLAINTEXT=YES \
    bash "$PROJECT_DIR/deploy/backup/backup.sh" > "$TEST_TMP/backup.log" 2>&1
then
  echo "ERROR: fallo la creacion del backup de aceptación." >&2
  sed -n '1,200p' "$TEST_TMP/backup.log" >&2
  exit 1
fi

mapfile -t BACKUP_ARCHIVES < <(find "$TEST_TMP/backups" -maxdepth 1 -type f -name 'sagab-*.tgz' -print)
if [[ "${#BACKUP_ARCHIVES[@]}" -ne 1 ]]; then
  echo "ERROR: se esperaba exactamente un archive de backup." >&2
  exit 1
fi

RESTORE_PGPASS="$TEST_TMP/restore.pgpass"
printf '127.0.0.1:%s:*:postgres:%s\n' \
  "$HOST_PORT" 'CI-Only-Postgres' > "$RESTORE_PGPASS"
chmod 600 "$RESTORE_PGPASS"

if ! PGHOST=127.0.0.1 \
  PGPORT="$HOST_PORT" \
  PGUSER=postgres \
  PGPASSFILE="$RESTORE_PGPASS" \
  SAGAB_RESTORE_ARCHIVE="${BACKUP_ARCHIVES[0]}" \
  SAGAB_RESTORE_DATABASE=sagab_restore_acceptance \
    bash "$PROJECT_DIR/deploy/backup/restore-drill.sh" \
    > "$TEST_TMP/restore.log" 2>&1
then
  echo "ERROR: fallo el simulacro de restauracion." >&2
  sed -n '1,240p' "$TEST_TMP/restore.log" >&2
  exit 1
fi

if ! grep -q '^RESTORE DRILL CORRECTO: sagab_restore_acceptance$' "$TEST_TMP/restore.log"; then
  echo "ERROR: el simulacro de restore no alcanzo su postcondicion." >&2
  sed -n '1,160p' "$TEST_TMP/restore.log" >&2
  exit 1
fi

echo "Aceptacion V37-V42 OK: permanencia SUPER_ADMIN, permisos, onboarding, concurrencia, particiones y backup/restore completo."
