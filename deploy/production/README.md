# Despliegue comercial de SAGAB

Este directorio contiene el perfil endurecido para un servidor Linux de una sola institución. No
convierte SAGAB en una plataforma multi-tenant: cada cliente debe tener stack, base, bucket,
dominio, secretos y backups independientes.

## Arquitectura

```text
Internet → Cloudflare HTTPS/WAF → Tunnel → Nginx:8080 → Spring:8080 → PostgreSQL:5432
                                       ↘              ↘ S3/R2 + SMTP
                                        Flyway one-shot ────────────↗
```

- Solo Nginx se liga a `127.0.0.1:8088` para diagnóstico local.
- Backend y PostgreSQL no tienen puertos publicados.
- `application_net` y `database_net` son redes Docker internas.
- El backend tiene una red separada de salida para R2/S3 y SMTP.
- Flyway debe terminar correctamente antes de que arranque el backend.
- El perfil `cloudflare` es opcional; también puede ejecutar `cloudflared` como servicio del host.
  El túnel es el único componente con salida directa a Cloudflare; Nginx permanece en redes
  internas.

## 1. Preparar el servidor

Requisitos mínimos: Linux actualizado, Docker Engine/Compose, `curl`, `openssl`, `sha256sum`,
firewall y un usuario de despliegue sin acceso público al socket Docker. No coloque el repositorio
ni secretos dentro del directorio público de un servidor web.

```bash
sudo install -d -m 700 -o "$USER" -g "$USER" /etc/sagab/secrets
umask 077
openssl rand -base64 48 > /etc/sagab/secrets/postgres_password
openssl rand -base64 48 > /etc/sagab/secrets/database_password
openssl rand -base64 48 > /etc/sagab/secrets/migrator_password
openssl rand -base64 64 > /etc/sagab/secrets/jwt_secret
openssl rand -base64 64 > /etc/sagab/secrets/download_signing_secret
```

Cree además `s3_access_key`, `s3_secret_key`, `smtp_password` y, si aplica,
`cloudflare_tunnel_token`. Todos deben ser archivos `0600` y contener un valor real. Use claves
distintas para `postgres`, `sagab_app`, `sagab_migrator`, JWT y firma de descargas. El correo es
obligatorio: SAGAB comercial no entrega contraseñas temporales.

Copie [production.env.example](production.env.example) fuera del repositorio:

```bash
install -m 600 deploy/production/production.env.example /etc/sagab/production.env
```

Edite únicamente rutas, hosts, bucket, dominio e imágenes. Nunca pegue secretos dentro del `.env`.

## 2. Construir imágenes y marca comercial

`compose.production.yaml` consume imágenes preconstruidas. La identidad de la institución se
inyecta durante el build de Vite, no al arrancar el contenedor:

```bash
docker build --pull \
  --build-arg VITE_INSTITUTION_NAME="Institución Educativa Ejemplo" \
  --build-arg VITE_INSTITUTION_SHORT="Ejemplo" \
  --build-arg VITE_APP_VERSION="1.0.0" \
  -t registry.example/sagab-frontend:sha-COMMIT frontend

docker build --pull \
  -t registry.example/sagab-backend:sha-COMMIT backend
```

Publique etiquetas para trazabilidad, pero configure en `production.env` exclusivamente referencias
inmutables `repositorio@sha256:digest`. Verifique además la firma Cosign de cada digest antes de
promocionarlo. Nunca use `latest` ni una etiqueta Git como referencia de ejecución. Una imagen
frontend representa una marca/cliente concreto; cambiar variables `VITE_*` exige reconstruirla.

El workflow `.github/workflows/production-images.yml` automatiza pruebas, aceptación de migraciones
en PostgreSQL efímero, build, auditoría y publicación en GHCR. Publica attestations SBOM/provenance
adjuntas a las imágenes. Configure las variables de repositorio
`VITE_INSTITUTION_NAME`, `VITE_INSTITUTION_SHORT` y `VITE_APP_VERSION` antes de crear una release.

## 3. Preflight, baseline único y primer despliegue

```bash
deploy/production/preflight.sh /etc/sagab/production.env
deploy/production/baseline.sh /etc/sagab/production.env
deploy/production/migrate-only.sh /etc/sagab/production.env

# Exporte los valores reales SAGAB_ONBOARDING_* descritos abajo.
deploy/production/onboard.sh /etc/sagab/production.env

# Exporte SAGAB_BOOTSTRAP_USERNAME/EMAIL/NOMBRES/APELLIDOS reales.
deploy/production/bootstrap-admin.sh /etc/sagab/production.env

deploy/production/deploy.sh /etc/sagab/production.env
```

`preflight.sh` comprueba permisos, secretos mínimos, HTTPS, imágenes versionadas y sintaxis Compose.
`baseline.sh` se ejecuta **una sola vez** sobre una instalación v36 sin historial: valida el
manifiesto de los SQL 01-36, ejecuta un preflight SQL de solo lectura y registra el baseline 36.
Flyway rechazará repetirlo o aceptar una base incompleta. Si una base existente ya tiene
`sagab.flyway_schema_history`, omita únicamente `baseline.sh` y ejecute `migrate-only.sh`.

El primer alta comercial necesita este orden exacto porque el backend no arranca con catálogos o
administración incompletos. `onboard.sh` recibe período, paralelos, materias y rubros reales en
variables `SAGAB_ONBOARDING_*`; `bootstrap-admin.sh` crea una sola cuenta propia sin contraseña
conocida y muestra una vez el token de activación. Después de `deploy.sh`, abra exclusivamente:

```text
https://DOMINIO-REAL/#/activar-cuenta?token=TOKEN-MOSTRADO-UNA-VEZ
```

Complete la activación y cierre la aceptación con:

```bash
export SAGAB_ACCEPTANCE_ADMIN_USERNAME='usuario-bootstrap-real'
deploy/production/acceptance.sh /etc/sagab/production.env
```

`deploy.sh` crea backup, descarga imágenes, ejecuta Flyway V37+ como tarea one-shot, conserva
volúmenes, espera healthchecks y ejecuta smoke tests. El backend no puede arrancar si validar o
migrar falla. Si una actualización falla y existe una release anterior registrada, vuelve
automáticamente a esas imágenes; nunca borra ni revierte la base.

Estado y backups lógicos se guardan por defecto en
`$XDG_STATE_HOME/sagab-production` o `$HOME/.local/state/sagab-production`. Puede fijar otra ruta con
`SAGAB_STATE_DIR`.

## 4. Cloudflare Tunnel

En Cloudflare Zero Trust cree un túnel administrado y una ruta publicada:

```text
Hostname: sagab.institucion.example
Service:  http://frontend:8080
```

Guarde el token en el archivo configurado y active en `production.env`:

```dotenv
COMPOSE_PROFILES=cloudflare
SAGAB_CLOUDFLARE_TUNNEL_TOKEN_FILE=/etc/sagab/secrets/cloudflare_tunnel_token
```

Vuelva a ejecutar `preflight.sh` y `deploy.sh`. El contenedor usa `--token-file`, ejecuta sin root y
expone métricas solo dentro de su red. Configure además en Cloudflare:

- Always Use HTTPS y TLS mínimo 1.2.
- WAF administrado.
- Rate limit para `POST /api/auth/login`, inicialmente en modo log/challenge.
- Alertas cuando el túnel esté degradado.
- Access para personal administrativo solo si existe un IdP. No bloquee a familias/estudiantes con
  una segunda autenticación que no puedan completar.

No abra 8088, 8080 ni 5432 en el firewall. El binding 8088 es exclusivamente loopback. Para alta
disponibilidad, ejecute una réplica del mismo túnel en otro servidor; otra réplica en el mismo host
no protege contra la caída del host.

## 5. Salud y smoke tests

```bash
docker compose -f compose.production.yaml --env-file /etc/sagab/production.env ps
deploy/production/smoke.sh /etc/sagab/production.env
```

Se verifica:

- `/healthz` devuelve 200.
- La API protegida devuelve 401 y un login falso devuelve el mensaje genérico.
- CSP, HSTS, anti-framing, `nosniff` y request ID están presentes.
- Flyway terminó en cero; DB, backend y frontend están `healthy`.
- Backend y DB no publican puertos.

El healthcheck backend usa el 401 esperado de `/api/auth/me`. Actuator/Prometheus escucha solo en
`127.0.0.1:9090` dentro del contenedor y no se publica; la integración con un recolector debe usar
una red/control explícito. Esto no sustituye un monitor externo que compruebe login, DB, R2/S3,
SMTP, trabajos programados y latencia.

## 6. Backup y restauración

Antes de cada actualización se crea un `pg_dump` lógico con SHA-256 cuando la DB ya está activa.
También puede ejecutarlo manualmente:

```bash
deploy/production/backup.sh /etc/sagab/production.env /ruta/cifrada/fuera-del-servidor
sha256sum --check /ruta/cifrada/fuera-del-servidor/sagab-FECHA.dump.sha256
```

Esto no es suficiente por sí solo para operación comercial. Exija:

- PITR mediante PostgreSQL administrado o pgBackRest/WAL-G.
- Copia cifrada fuera del host.
- Versionado/lifecycle del bucket R2/S3.
- Retención definida y alertas por backup atrasado.
- Restauración mensual en una base nueva y aislada.

Para un respaldo portable que incluya manifiesto de storage, checksum y cifrado opcional use
`deploy/backup/backup.sh`. Para la restauración de ensayo, siempre sobre una base nueva:

```bash
export SAGAB_RESTORE_ARCHIVE=/ruta/absoluta/sagab-FECHA.tar.age
export PGPASSFILE=/ruta/segura/pgpass
export PGUSER=operador_restore
deploy/backup/restore-drill.sh
```

Valide conteos, constraints, login, auditoría, PDFs y adjuntos del bucket antes de aprobar la copia.

## 7. Rollback

```bash
deploy/production/rollback.sh
```

El rollback conmuta a las imágenes anteriores, espera salud y repite smoke tests. No ejecuta
`docker compose down -v`, no elimina uploads y no revierte SQL. Las migraciones de producción deben
seguir el patrón expand/contract y ser compatibles con la release anterior; ante un cambio de datos
se corrige hacia adelante. Restaurar DB es el último recurso y puede perder datos hasta el RPO.

## 8. Migraciones

Los scripts actuales de `/docker-entrypoint-initdb.d` solo se ejecutan cuando PostgreSQL crea un
volumen vacío y dejan el esquema en v36. `baseline.sh` registra esa versión de forma explícita;
después, el servicio `migration` usa el lock, checksums e historial de Flyway para V37 y posteriores
(actualmente hasta V42).
Nunca vuelva a ejecutar los SQL legados sobre un volumen en uso, nunca habilite
`baselineOnMigrate` y nunca use `flyway repair` sin investigar y aprobar el cambio de checksum.

Para inspeccionar el estado sin migrar:

```bash
docker compose -f compose.production.yaml --env-file /etc/sagab/production.env \
  run --rm --no-deps migration info
```

Toda migración futura debe ser aditiva y compatible con la versión anterior para conservar un
rollback seguro de aplicación.

## 9. Limitaciones obligatorias

Antes de vender, también deben estar cerrados y verificados:

- Restore/PITR real del proveedor, copia cifrada fuera del host y política de retención aprobada.
- Canal privado real en `SECURITY.md`, licencia/EULA y propiedad intelectual definidas.
- Monitoreo/alertas con responsables y prueba de entrega SMTP extremo a extremo.
- Revisión legal/LOPDP y designación del delegado de protección de datos cuando corresponda.
- Verificación de firma, SBOM y hallazgos de cada digest promovido.
- Prueba de carga para ajustar los límites de CPU, RAM, pool y tamaños.
- Prueba de recuperación del bucket y de la base con RPO/RTO medidos.

## 10. Operación segura

- Semanal: errores 5xx, espacio, backups, túnel, dependencias y bucket.
- Mensual: restauración de muestra, parches de imágenes y revisión de auditoría/retención.
- Por release: pruebas completas, scan, backup, deploy, smoke y rollback ensayado.
- Nunca use Quick Tunnel ni planes gratuitos/efímeros con datos institucionales.
- Nunca ejecute `docker compose down -v` en producción.
