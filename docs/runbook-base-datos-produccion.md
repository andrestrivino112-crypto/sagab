# Runbook de base de datos SAGAB para producción

## Principios

- Las migraciones `database/01` a `36` son un legado inmutable. Su checksum está en
  `database/legacy-manifest.sha256`; nunca se renombran ni se corrigen en sitio.
- Una base existente se valida como v36 y se baselina una sola vez. `baselineOnMigrate` está
  deshabilitado para no aceptar por accidente otra base.
- `sagab_owner` es propietario técnico NOLOGIN. Flyway se conecta únicamente como
  `sagab_migrator`, un login sin superusuario, CREATEROLE ni CREATEDB que ejecuta
  `SET LOCAL ROLE sagab_owner` dentro de cada migración. La aplicación sigue conectando como
  `sagab_app`, sin DDL.
- Cada cliente comercial usa una base/stack dedicado. Este esquema no implementa aislamiento
  multitenant para alojar instituciones diferentes en una misma base.
- Las conexiones operativas usan un `PGPASSFILE` con modo `600` y el gestor de secretos. La
  única excepción de arranque es la variable psql que rota el password SCRAM del migrador;
  introdúzcala fuera del historial de shell y elimínela del entorno al terminar.

## 1. Ventana previa y backup

Detenga escrituras del backend o active su modo de mantenimiento. Para storage local defina su
ruta persistente; para S3/R2 proporcione un inventario versionado correspondiente a la misma
ventana:

```bash
export PGDATABASE=sagab
export PGUSER='<login_nominal_miembro_de_sagab_backup>'
export PGPASSFILE='/ruta/privada/pgpass'
export SAGAB_BACKUP_DIR='/ruta/dedicada/backups'
export SAGAB_BACKUP_QUIESCED=YES
export SAGAB_STORAGE_DIR='/ruta/persistente/uploads'
export SAGAB_BACKUP_AGE_RECIPIENT='<recipient_age>'
bash deploy/backup/backup.sh
```

El backup no está aprobado hasta restaurarlo en una base aislada. Conserve el dump cifrado, su
checksum y la evidencia fuera del servidor. Para RPO menor a un día, habilite además backup
físico/PITR con WAL en el proveedor; `pg_dump` es la copia lógica portable, no PITR.

## 2. Aprovisionar roles y baseline único de una instalación v36

Primero, conectado localmente como `postgres`, cree/rote los roles. La clave no debe escribirse
en el repositorio ni en el historial de shell:

```bash
read -rsp 'Clave nueva de sagab_migrator: ' SAGAB_MIGRATOR_PASSWORD; echo
PGUSER=postgres psql -X -v ON_ERROR_STOP=1 \
  --set=migrator_password="$SAGAB_MIGRATOR_PASSWORD" \
  --file=deploy/database/provision-roles.sql
unset SAGAB_MIGRATOR_PASSWORD
```

El script transfiere solo los objetos de `sagab`/`auditoria` al owner NOLOGIN, deja
`sagab_auditor`, `sagab_readonly` y `sagab_backup` como grupos NOLOGIN, y elimina el SELECT
global heredado de reportería. Para backups cree un login nominal y concédale únicamente
`sagab_backup`; para reportería no conceda tablas directas, solo futuras vistas sanitizadas.

Configure también `FLYWAY_URL`, `FLYWAY_USER` y `FLYWAY_PASSWORD` desde secretos. El rol debe
ser exactamente `sagab_migrator`; V37 rechaza `postgres` u otro login privilegiado.

```bash
bash deploy/database/baseline-flyway.sh
```

El script primero verifica los checksums heredados y ejecuta un preflight de solo lectura. Si
detecta una base parcial, duplicados de username/comprobante o sobrepagos, se detiene sin crear
historial. Revise `flyway info` antes de continuar.

## 3. Migrar de V37 a V42

```bash
bash deploy/database/migrate-flyway.sh
```

- V37 crea `token_credencial`, neutraliza solo los hashes `SUPER_ADMIN` heredados sin rotar,
  deja reportería sin acceso directo y aplica unicidad de username sin distinguir mayúsculas.
- V38 serializa pagos por obligación y hace único el hash de comprobante.
- V39 usa allowlists cerradas por tabla para los nuevos JSON de auditoría y registra
  `session_user` como actor de BD; una columna futura no se audita hasta revisión de privacidad.
- V40 instala políticas de retención desactivadas/bloqueadas por defecto y mantenimiento de
  particiones que puede rescatar filas de la partición DEFAULT sin eliminarlas.
- V41 alinea `token_credencial.token_hash` con el contrato JPA sin cambiar su longitud ni la
  validación SHA-256.
- V42 impide desactivar, eliminar o retirar el rol a una cuenta `SUPER_ADMIN`; el bloqueo temporal
  por intentos fallidos continúa funcionando sin cambiar el estado permanente de la cuenta.

## 4. Crear el primer administrador propio

Si V37 neutralizó las únicas cuentas heredadas, cree una cuenta específica del cliente y un token
de activación de 30 minutos:

```bash
export SAGAB_BOOTSTRAP_USERNAME='<username_unico>'
export SAGAB_BOOTSTRAP_EMAIL='<correo_del_responsable>'
export SAGAB_BOOTSTRAP_NOMBRES='<nombres>'
export SAGAB_BOOTSTRAP_APELLIDOS='<apellidos>'
bash deploy/database/bootstrap-admin.sh
```

El script genera una contraseña aleatoria descartable, persiste solo BCrypt, crea un token
aleatorio de 256 bits y guarda únicamente su SHA-256. El token en claro se muestra una sola vez.
Entréguelo por un canal diferente y complete la activación antes de su vencimiento. El bootstrap
se niega a crear otra cuenta cuando ya existe un `SUPER_ADMIN` activo.

## 5. Onboarding académico y financiero

V37–V42 no cambian silenciosamente el catálogo heredado. El operador suministra la configuración
aprobada de la institución como JSON:

```bash
psql -X -v ON_ERROR_STOP=1 \
  --set=period_name='<periodo>' \
  --set=academic_year='<YYYY-YYYY>' \
  --set=start_date='<YYYY-MM-DD>' \
  --set=end_date='<YYYY-MM-DD>' \
  --set=parallels_json="$(< /ruta/privada/paralelos.json)" \
  --set=subjects_json="$(< /ruta/privada/materias.json)" \
  --set=fees_json="$(< /ruta/privada/rubros.json)" \
  --file=deploy/database/onboard-institution.sql
```

La operación es transaccional, rechaza conflictos y deja exactamente un período activo. No hay
nombres institucionales ni valores monetarios predeterminados en el script.

Para un stack comercial nuevo, configure `SAGAB_INCLUDE_LEGACY_CATALOG=false` antes de crear la
base. Esto omite las semillas 32/18; el onboarding anterior pasa a ser obligatorio antes de
habilitar tráfico. `true` existe solo para compatibilidad/desarrollo y conserva el catálogo viejo.

Al cerrar la ventana, valide Flyway, bootstrap y onboarding y deshabilite el login migrador:

```bash
PGUSER=postgres psql -X -v ON_ERROR_STOP=1 \
  --file=deploy/database/disable-migrator.sql
```

La próxima ventana comienza ejecutando de nuevo `provision-roles.sql` con una clave distinta;
esto rota SCRAM y vuelve a habilitar `LOGIN`. No conceda `sagab_owner` a cuentas humanas.

## 6. Retención y auditoría histórica

`auditoria.politica_retencion` nace deshabilitada, con bloqueo legal y sin número de días. Un
responsable LOPDP/legal debe aprobar por categoría el plazo, exportación y levantamiento de hold.
La función siguiente solo cuenta candidatos:

```sql
SELECT * FROM auditoria.fn_evaluar_retencion();
```

V40 no contiene ninguna función de borrado automático. La redacción histórica de PII sí puede
ejecutarse manualmente y por lotes con el dueño del esquema:

```sql
SELECT auditoria.fn_redactar_historico(now() - interval '1 day', 1000);
```

Repita, monitoreando locks y conteos, hasta obtener cero. Esta operación elimina únicamente los
campos prohibidos de los JSON, no las filas ni sus ids/fechas/operaciones.

## 7. Restore drill

```bash
export SAGAB_RESTORE_ARCHIVE='/ruta/absoluta/sagab-fecha.tar.age'
export SAGAB_BACKUP_AGE_IDENTITY='/ruta/privada/identity.txt'
bash deploy/backup/restore-drill.sh
```

El cluster aislado debe tener previamente los seis roles SAGAB; el dump conserva owners y ACL,
pero nunca contiene passwords de roles. El script verifica checksum, rutas del archive, contenido,
restauración en una base cuyo nombre empieza por `sagab_restore_`, constraints, triggers, Flyway,
permisos, pagos, semillas, PII nueva, particiones y conteos exactos. Para storage local extrae en
un directorio temporal y valida cada SHA-256; para storage de objetos solo puede validar el
manifest versionado y la recuperación real debe probarse con el proveedor. Nunca sobrescribe ni
elimina una base. Al terminar deja el restore para smoke tests y muestra el comando explícito.

## Criterio de aprobación

- `flyway validate` verde hasta V42.
- Al menos un `SUPER_ADMIN` propio activado; ninguna credencial heredada conocida activa.
- Mes actual y tres siguientes particionados; ninguna fila cubierta permanece en DEFAULT.
- Backup DB + storage cifrado, checksum correcto y restore drill exitoso.
- Pruebas concurrentes demuestran que pagos aprobados nunca exceden la obligación.
- Política de retención aprobada; RPO/RTO medidos y PITR probado cuando se requiera.

La regresión reproducible de base de datos es:

```bash
database/tests/acceptance-v37-v41.sh
```

Crea PostgreSQL 17 sobre `tmpfs`, omite catálogo heredado, provisiona roles, aplica V37–V42,
ejecuta contratos de naming/allowlist/permisos, onboarding, dos aprobaciones simultáneas, horizonte
de particiones y un ciclo completo de backup/restauración con storage. Nunca monta ni modifica el
volumen real de SAGAB.
