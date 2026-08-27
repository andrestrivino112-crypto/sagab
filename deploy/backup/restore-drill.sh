#!/usr/bin/env bash
set -euo pipefail
umask 077

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
VERIFY_SQL="$PROJECT_DIR/deploy/backup/verify.sql"
COUNTS_SQL="$PROJECT_DIR/deploy/backup/table-counts.sql"

: "${PGUSER:?Defina PGUSER con permisos para crear una BD aislada}"
: "${PGPASSFILE:?Defina PGPASSFILE; no pase passwords por argv}"
: "${SAGAB_RESTORE_ARCHIVE:?Defina la ruta absoluta al .tar.age o .tgz}"

if [[ "$SAGAB_RESTORE_ARCHIVE" != /* || ! -f "$SAGAB_RESTORE_ARCHIVE" ]]; then
  echo "ERROR: SAGAB_RESTORE_ARCHIVE debe ser un archivo absoluto existente." >&2
  exit 1
fi
if [[ ! -f "$SAGAB_RESTORE_ARCHIVE.sha256" ]]; then
  echo "ERROR: falta el checksum lateral $SAGAB_RESTORE_ARCHIVE.sha256." >&2
  exit 1
fi
if [[ ! -f "$PGPASSFILE" || "$(stat -c '%a' "$PGPASSFILE")" != "600" ]]; then
  echo "ERROR: PGPASSFILE debe existir y tener permisos 600." >&2
  exit 1
fi

command -v createdb >/dev/null 2>&1 || { echo "ERROR: falta createdb." >&2; exit 1; }
command -v pg_restore >/dev/null 2>&1 || { echo "ERROR: falta pg_restore." >&2; exit 1; }
command -v psql >/dev/null 2>&1 || { echo "ERROR: falta psql." >&2; exit 1; }

if [[ "$(psql -X --dbname=postgres -Atqc "SELECT count(*) FROM pg_roles WHERE rolname IN ('sagab_owner','sagab_migrator','sagab_app','sagab_auditor','sagab_readonly','sagab_backup')")" != "6" ]]; then
  echo "ERROR: el cluster destino debe tener los seis roles SAGAB antes del restore." >&2
  exit 1
fi

archive_dir="$(dirname "$SAGAB_RESTORE_ARCHIVE")"
archive_name="$(basename "$SAGAB_RESTORE_ARCHIVE")"
(cd "$archive_dir" && sha256sum --check "$archive_name.sha256")

staging="$(mktemp -d /tmp/sagab-restore-drill.XXXXXX)"
cleanup() {
  if [[ -n "${staging:-}" && "$staging" == /tmp/sagab-restore-drill.* && -d "$staging" ]]; then
    find "$staging" -mindepth 1 -delete
    rmdir "$staging"
  fi
}
trap cleanup EXIT

validate_tar_entries() {
  local entry
  while IFS= read -r entry; do
    case "$entry" in
      /*|../*|*/../*|*/..) echo "ERROR: ruta insegura en archive: $entry" >&2; exit 1 ;;
    esac
  done
}

case "$SAGAB_RESTORE_ARCHIVE" in
  *.tar.age)
    : "${SAGAB_BACKUP_AGE_IDENTITY:?Defina la identidad age para descifrar}"
    command -v age >/dev/null 2>&1 || { echo "ERROR: falta age." >&2; exit 1; }
    age --decrypt --identity "$SAGAB_BACKUP_AGE_IDENTITY" \
      --output "$staging/bundle.tar" "$SAGAB_RESTORE_ARCHIVE"
    tar --list --file="$staging/bundle.tar" | validate_tar_entries
    mkdir "$staging/content"
    tar --extract --file="$staging/bundle.tar" --directory="$staging/content"
    ;;
  *.tgz)
    tar --list --gzip --file="$SAGAB_RESTORE_ARCHIVE" | validate_tar_entries
    mkdir "$staging/content"
    tar --extract --gzip --file="$SAGAB_RESTORE_ARCHIVE" --directory="$staging/content"
    ;;
  *) echo "ERROR: extension no soportada; use .tar.age o .tgz." >&2; exit 1 ;;
esac

content="$staging/content"
for required in database.dump database.list table-counts.tsv metadata.txt CONTENTS.sha256; do
  [[ -f "$content/$required" ]] || { echo "ERROR: falta $required en el backup." >&2; exit 1; }
done
(cd "$content" && sha256sum --check CONTENTS.sha256)
pg_restore --list "$content/database.dump" >/dev/null

target="${SAGAB_RESTORE_DATABASE:-sagab_restore_$(date -u +%Y%m%d_%H%M%S)}"
if [[ ! "$target" =~ ^sagab_restore_[a-z0-9_]+$ ]]; then
  echo "ERROR: el nombre debe iniciar sagab_restore_ y usar solo minusculas/numeros/_." >&2
  exit 1
fi
if psql -X --dbname=postgres -Atqc "SELECT 1 FROM pg_database WHERE datname = '$target'" | grep -q '^1$'; then
  echo "ERROR: la base aislada $target ya existe; no se sobrescribira." >&2
  exit 1
fi

createdb --maintenance-db=postgres "$target"
echo "Base aislada creada: $target"
echo "Si el drill falla, se conserva para diagnostico; no se elimina automaticamente."

pg_restore --single-transaction \
  --dbname="$target" "$content/database.dump"
PGDATABASE="$target" psql -X -v ON_ERROR_STOP=1 --file="$VERIFY_SQL"
PGDATABASE="$target" psql -X -v ON_ERROR_STOP=1 --file="$COUNTS_SQL" \
  > "$staging/restored-counts.tsv"
diff --unified "$content/table-counts.tsv" "$staging/restored-counts.tsv"

if [[ -f "$content/storage.tar" ]]; then
  [[ -f "$content/storage-files.sha256" ]] || {
    echo "ERROR: falta manifest de checksums del storage local." >&2
    exit 1
  }
  tar --list --file="$content/storage.tar" | validate_tar_entries
  mkdir "$staging/storage-restored"
  tar --extract --no-same-owner --no-same-permissions \
    --file="$content/storage.tar" --directory="$staging/storage-restored"
  # Se restauran bytes, no propietario/permisos del host de origen. Comparar
  # metadatos con `tar --compare` produciría un falso fallo precisamente por
  # `--no-same-owner/--no-same-permissions`; los SHA-256 validan el contenido.
  (cd "$staging/storage-restored" && \
    sha256sum --check --strict "$content/storage-files.sha256")
elif [[ ! -f "$content/storage-manifest.txt" ]]; then
  echo "ERROR: el backup no contiene storage ni manifest de objetos." >&2
  exit 1
fi

echo "RESTORE DRILL CORRECTO: $target"
echo "La base queda aislada para smoke tests. Tras aprobar evidencia, elimine solo esta base con:"
echo "  dropdb --maintenance-db=postgres $target"
