#!/usr/bin/env bash
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
COUNTS_SQL="$PROJECT_DIR/deploy/backup/table-counts.sql"

: "${PGDATABASE:?Defina PGDATABASE=sagab}"
: "${PGUSER:?Defina PGUSER con un rol de backup de solo lectura}"
: "${PGPASSFILE:?Defina PGPASSFILE; no pase passwords por argv}"
: "${SAGAB_BACKUP_DIR:?Defina un directorio absoluto y dedicado para backups}"
: "${SAGAB_BACKUP_QUIESCED:?Detenga escrituras de la aplicacion y defina SAGAB_BACKUP_QUIESCED=YES}"

if [[ "$PGDATABASE" != "sagab" || "$SAGAB_BACKUP_QUIESCED" != "YES" ]]; then
  echo "ERROR: se exige PGDATABASE=sagab y SAGAB_BACKUP_QUIESCED=YES." >&2
  exit 1
fi
if [[ "$SAGAB_BACKUP_DIR" != /* || "$SAGAB_BACKUP_DIR" == "/" || "$SAGAB_BACKUP_DIR" == "$HOME" ]]; then
  echo "ERROR: SAGAB_BACKUP_DIR debe ser una ruta absoluta dedicada, no / ni HOME." >&2
  exit 1
fi
if [[ ! -d "$SAGAB_BACKUP_DIR" || ! -w "$SAGAB_BACKUP_DIR" ]]; then
  echo "ERROR: SAGAB_BACKUP_DIR debe existir y ser escribible." >&2
  exit 1
fi
if [[ ! -f "$PGPASSFILE" || "$(stat -c '%a' "$PGPASSFILE")" != "600" ]]; then
  echo "ERROR: PGPASSFILE debe existir y tener permisos 600." >&2
  exit 1
fi
if [[ -z "${SAGAB_STORAGE_DIR:-}" && -z "${SAGAB_STORAGE_MANIFEST:-}" ]]; then
  echo "ERROR: defina SAGAB_STORAGE_DIR (local) o SAGAB_STORAGE_MANIFEST (S3/R2 versionado)." >&2
  exit 1
fi
if [[ -n "${SAGAB_STORAGE_DIR:-}" ]]; then
  if [[ "$SAGAB_STORAGE_DIR" != /* || "$SAGAB_STORAGE_DIR" == "/" || ! -d "$SAGAB_STORAGE_DIR" ]]; then
    echo "ERROR: SAGAB_STORAGE_DIR debe ser un directorio absoluto valido y no / ." >&2
    exit 1
  fi
fi
if [[ -n "${SAGAB_STORAGE_MANIFEST:-}" && ! -f "$SAGAB_STORAGE_MANIFEST" ]]; then
  echo "ERROR: SAGAB_STORAGE_MANIFEST no existe." >&2
  exit 1
fi

command -v pg_dump >/dev/null 2>&1 || { echo "ERROR: falta pg_dump." >&2; exit 1; }
command -v pg_restore >/dev/null 2>&1 || { echo "ERROR: falta pg_restore." >&2; exit 1; }
command -v psql >/dev/null 2>&1 || { echo "ERROR: falta psql." >&2; exit 1; }

if [[ "$(psql -X -Atqc "SELECT pg_has_role(current_user, 'sagab_backup', 'MEMBER')")" != "t" ]]; then
  echo "ERROR: PGUSER debe ser un login nominal miembro de sagab_backup." >&2
  exit 1
fi

if [[ -n "${SAGAB_BACKUP_AGE_RECIPIENT:-}" ]]; then
  command -v age >/dev/null 2>&1 || { echo "ERROR: falta age para cifrar el backup." >&2; exit 1; }
elif [[ "${SAGAB_BACKUP_ALLOW_PLAINTEXT:-NO}" != "YES" ]]; then
  echo "ERROR: defina SAGAB_BACKUP_AGE_RECIPIENT o acepte explicitamente plaintext con SAGAB_BACKUP_ALLOW_PLAINTEXT=YES." >&2
  exit 1
fi

staging="$(mktemp -d "$SAGAB_BACKUP_DIR/.sagab-backup.XXXXXX")"
cleanup() {
  if [[ -n "${staging:-}" && "$staging" == "$SAGAB_BACKUP_DIR"/.sagab-backup.* && -d "$staging" ]]; then
    find "$staging" -mindepth 1 -delete
    rmdir "$staging"
  fi
}
trap cleanup EXIT

timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
base="sagab-$timestamp"

pg_dump --format=custom \
  --lock-wait-timeout=30s --file="$staging/database.dump"
pg_restore --list "$staging/database.dump" > "$staging/database.list"
psql -X -v ON_ERROR_STOP=1 --file="$COUNTS_SQL" > "$staging/table-counts.tsv"

{
  echo "created_at_utc=$timestamp"
  echo "database=$PGDATABASE"
  echo "postgres_server_version=$(psql -X -Atqc 'SHOW server_version')"
  echo "storage_mode=$([[ -n "${SAGAB_STORAGE_DIR:-}" ]] && echo local || echo object-manifest)"
} > "$staging/metadata.txt"

if [[ -n "${SAGAB_STORAGE_DIR:-}" ]]; then
  if find "$SAGAB_STORAGE_DIR" -mindepth 1 ! -type f ! -type d -print -quit | grep -q .; then
    echo "ERROR: storage local contiene symlinks o archivos especiales no admitidos." >&2
    exit 1
  fi
  tar --create --file="$staging/storage.tar" --directory="$SAGAB_STORAGE_DIR" .
  (
    cd "$SAGAB_STORAGE_DIR"
    find . -type f -print0 | sort -z | xargs -0 -r sha256sum
  ) > "$staging/storage-files.sha256"
else
  cp -- "$SAGAB_STORAGE_MANIFEST" "$staging/storage-manifest.txt"
fi

content_files=(database.dump database.list table-counts.tsv metadata.txt)
if [[ -f "$staging/storage.tar" ]]; then
  content_files+=(storage.tar storage-files.sha256)
else
  content_files+=(storage-manifest.txt)
fi
(cd "$staging" && sha256sum "${content_files[@]}" > CONTENTS.sha256)

if [[ -n "${SAGAB_BACKUP_AGE_RECIPIENT:-}" ]]; then
  archive="$SAGAB_BACKUP_DIR/$base.tar.age"
  tar --create --directory="$staging" . | age --recipient "$SAGAB_BACKUP_AGE_RECIPIENT" --output "$archive"
else
  archive="$SAGAB_BACKUP_DIR/$base.tgz"
  tar --create --gzip --file="$archive" --directory="$staging" .
fi

(cd "$SAGAB_BACKUP_DIR" && sha256sum "$(basename "$archive")" > "$(basename "$archive").sha256")

echo "Backup creado: $archive"
echo "Checksum: $archive.sha256"
echo "La copia solo se considera valida despues de ejecutar restore-drill.sh."
