# Cómo ejecutar SAGAB desde cero

La ruta recomendada es Docker Compose porque usa exactamente PostgreSQL 17, Java 17, Node 22 y Nginx definidos por el proyecto. El acceso integrado real es `http://localhost:8088`; la API también queda en loopback `http://localhost:8080`; PostgreSQL no publica puerto.

## 1. Requisitos

- Git.
- Docker Engine y Docker Compose v2 (`docker compose`, no es obligatorio `docker-compose`).
- Al menos 4 GB libres de RAM y espacio para imágenes/volúmenes.
- Opcional para desarrollo sin Docker: Java 17, Maven 3.9+, Node 22 LTS/npm y PostgreSQL 17 (15+ compatible con el SQL utilizado, pero 17 es lo verificado).

Compruebe:

```bash
git --version
docker --version
docker compose version
```

## 2. Preparar el repositorio y secretos

Desde la raíz:

```bash
cp .env.example .env
openssl rand -base64 36
openssl rand -base64 36
openssl rand -base64 36
openssl rand -base64 48
openssl rand -base64 48
```

Copie resultados distintos en `SAGAB_POSTGRES_PASSWORD`, `SAGAB_DB_PASSWORD`,
`SAGAB_DB_MIGRATOR_PASSWORD`, `SAGAB_JWT_SECRET` y
`SAGAB_DOWNLOAD_SIGNING_SECRET`. No incluya espacios alrededor de `=` y no confirme `.env`; Git
lo ignora. Para local conserve:

```dotenv
SAGAB_CORS=http://localhost:8088
```

Verifique la configuración sin mostrar secretos:

```bash
docker compose --env-file .env config --quiet
git check-ignore .env
```

## 3. Arranque integrado con Docker

```bash
docker compose --env-file .env up --build -d
docker compose --env-file .env ps
```

En el primer arranque se crea el legado v36, `database-prepare` valida su forma y aprovisiona
roles, y Flyway aplica V37–V42 antes del backend. Sobre un volumen antiguo, el puente local solo
admite las migraciones aditivas 33–36 que falten y después exige el mismo preflight; una base
parcial o desconocida detiene el arranque. Espere a que `database` y `backend` estén `healthy` y
que `database-prepare`/`migration` terminen con código 0.

```bash
docker compose --env-file .env logs --tail=200 database
docker compose --env-file .env logs --tail=200 backend
```

Abra `http://localhost:8088`. Comprobaciones sin credenciales:

```bash
curl -I http://localhost:8088/
curl -i http://localhost:8088/api/auth/me
```

La primera debe ser 200; `/api/auth/me` debe ser 401 sin token. Ese 401 confirma que Nginx alcanza el backend y que la seguridad sigue activa.

El Compose local usa `SAGAB_INVITATION_DELIVERY=ADMIN_LINK`: después de matricular, la pantalla muestra una sola vez el enlace con el que el estudiante define su contraseña. Para probar envío real y conservar ese respaldo visual, configure SMTP y use `BOTH`; el correo incluirá código de matrícula, usuario y enlace. Si una cuenta ya estaba pendiente, un `SUPER_ADMIN` puede abrir **Gestión de cuentas**, buscarla y pulsar **Restablecer** para generar otro enlace. Producción fuerza `EMAIL`, exige SMTP y nunca devuelve el enlace al administrador. La cédula no se utiliza como contraseña en ningún entorno.

### Crear la primera cuenta local propia

Las dos cuentas históricas conocidas quedan inactivas al aplicar V37. Si todavía no existe un
`SUPER_ADMIN` propio, defina la identidad real del responsable y ejecute:

```bash
export SAGAB_BOOTSTRAP_USERNAME='<usuario_unico>'
export SAGAB_BOOTSTRAP_EMAIL='<correo_real>'
export SAGAB_BOOTSTRAP_NOMBRES='<nombres>'
export SAGAB_BOOTSTRAP_APELLIDOS='<apellidos>'
bash deploy/database/bootstrap-admin-local.sh
```

El comando no imprime contraseña: muestra una sola vez un token de 256 bits. Cópielo en la ruta
`http://localhost:8088/#/activar-cuenta?token=TOKEN`, elija una contraseña de 8–64 caracteres y
después elimine el token de cualquier portapapeles/nota. El script rechaza crear otro bootstrap si
ya existe un `SUPER_ADMIN` activo.

### Detener sin borrar datos

```bash
docker compose --env-file .env down
```

No use `down -v` en una instalación con datos: elimina los volúmenes. Para actualizar código conservando datos:

```bash
docker compose --env-file .env up --build -d
```

Importante: los scripts de `/docker-entrypoint-initdb.d` solo se ejecutan al crear un volumen
vacío. Las actualizaciones posteriores pertenecen exclusivamente a Flyway; no ejecute scripts
legados sueltos ni el inicializador completo sobre el volumen.

## 4. Base de datos manual

Esta alternativa presupone que `psql`/`createdb` pueden conectarse como un usuario con permisos para crear base/roles/esquemas.

```bash
export SAGAB_DB_PASSWORD="$(openssl rand -base64 36)"
bash database/setup_db.sh
```

El script exige el secreto, usa `ON_ERROR_STOP` y rota `sagab_app`, pero solo deja el legado v36.
No arranque la API todavía: aprovisione roles, haga el baseline 36 y migre hasta V42 siguiendo
`docs/runbook-base-datos-produccion.md`. No lo ejecute repetidamente ni lo use como actualización.
Semillas de demostración (`05`, `08`, `11`, `24`) y cuentas nominales (`07`, `10`) no deben
cargarse en producción.

Para conectar la API:

```bash
export SAGAB_DB_HOST=localhost
export SAGAB_DB_PORT=5432
export SAGAB_DB_NAME=sagab
export SAGAB_DB_USER=sagab_app
export SAGAB_JWT_SECRET="$(openssl rand -base64 48)"
```

No pegue estos valores en scripts versionados ni comandos que queden en tickets/logs.

## 5. Backend en desarrollo

```bash
cd backend
mvn clean test
mvn spring-boot:run
```

Puerto real: `8080` (o `PORT`). El arranque falla deliberadamente si no existen `SAGAB_DB_PASSWORD` y `SAGAB_JWT_SECRET`. También falla si una migración falta, porque Hibernate usa `ddl-auto=validate`.

## 6. Frontend en desarrollo

En otra terminal:

```bash
cd frontend
cp .env.example .env
npm ci
npm run dev
```

Puerto real: `5173`. Revise `frontend/.env.example`; `VITE_API_URL` puede apuntar a `http://localhost:8080` o usar el proxy configurado. Para producción frontend:

```bash
npm run type-check
npm run lint
npm run test:super-admin
npm run build
```

El resultado queda en `frontend/dist`.

Para regenerar los manuales HTML y PDF A4 necesita Chromium disponible en `PATH`:

```bash
node docs/generar-manual-usuario.mjs
node docs/generar-documentacion.mjs
```

Si el ejecutable tiene otra ruta, defina `SAGAB_CHROMIUM_BIN`. Use
`SAGAB_CHROMIUM_NO_SANDBOX=1` únicamente dentro de un contenedor de generación aislado; no es el
valor recomendado para un escritorio o servidor normal.

## 7. Pruebas completas

```bash
cd backend
mvn clean test

cd ../frontend
npm run type-check
npm run lint
npm run test:super-admin
npm run build
npm audit

cd ..
bash -n database/setup_db.sh deploy/docker/init-db.sh
docker compose --env-file .env config --quiet
bash database/tests/acceptance-v37-v41.sh
```

ESLint 10 revisa TypeScript y las reglas de React Hooks con cero advertencias permitidas. Dos tests
de repositorio PostgreSQL se omiten en el perfil unitario normal. La aceptación aislada crea
PostgreSQL 17 sobre `tmpfs` y cubre migraciones, permisos, onboarding, concurrencia, particiones y
backup/restore completo sin tocar el volumen local.

## 8. Cloudflare Tunnel

### Qué es y qué se expone

`cloudflared` crea una conexión saliente entre el equipo y Cloudflare; no exige abrir un puerto entrante del router. En SAGAB debe apuntar al único frontend/proxy integrado: **`http://localhost:8088`**. No apunte a 8080 y nunca a PostgreSQL.

La [documentación oficial de Quick Tunnels](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/do-more-with-tunnels/trycloudflare/) los limita a pruebas/desarrollo y genera un subdominio aleatorio `trycloudflare.com`. Para producción, Cloudflare recomienda un [túnel administrado](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/get-started/create-remote-tunnel/) y permite proteger la aplicación con Access.

### Instalar y comprobar

Use siempre la [página oficial de descargas](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/downloads/). En Arch/Omarchy:

```bash
sudo pacman -Syu cloudflared
cloudflared --version
```

En Debian/Ubuntu use el repositorio/paquete oficial indicado por Cloudflare. En macOS: `brew install cloudflared`. En Windows instale el MSI oficial y ejecute `cloudflared.exe --version`.

### Quick Tunnel para demostración

Primero confirme SAGAB local:

```bash
curl -I http://localhost:8088/
```

Después, en una terminal separada:

```bash
cloudflared tunnel --url http://localhost:8088
```

Espere la URL `https://<aleatorio>.trycloudflare.com`. Abra esa URL y compruebe login, un endpoint protegido y la carga de un asset. Mantenga el proceso abierto. Para detenerlo, pulse `Ctrl+C`. La URL deja de ser válida y cambia al iniciar otro Quick Tunnel.

Si existe `~/.cloudflared/config.yaml`, Quick Tunnel puede no funcionar; muévalo temporalmente de forma segura o use `--config` con una configuración adecuada, según la documentación oficial. No publique la URL en canales abiertos con datos reales.

### Túnel permanente con dominio

Para producción, en Cloudflare Zero Trust/One:

1. Agregue y valide el dominio en Cloudflare.
2. Vaya a **Networking → Tunnels**, cree un túnel remoto y copie el comando/token de instalación.
3. Añada una ruta de aplicación publicada, por ejemplo `sagab.institucion.edu`, con servicio `http://localhost:8088`.
4. Cree una aplicación Cloudflare Access y limite usuarios/grupos/MFA.
5. Ejecute `cloudflared` como servicio no root; supervise estado `Healthy` y renueve/rote el token.
6. Configure `SAGAB_CORS` con el origen exacto si alguna llamada cruza orígenes; con Nginx y `/api` en el mismo hostname normalmente no hay CORS cruzado.

Cloudflare documenta que un túnel administrado puede instalarse desde el dashboard; el token es un secreto. No lo agregue a Compose, Git, capturas o este manual.

### Cambiar el puerto

Si cambia el mapeo de Nginx en `compose.yaml`, por ejemplo `127.0.0.1:9090:8080`, cambie el origen
a `http://localhost:9090` y pruebe local antes del túnel. Cambiar `PORT` del backend no cambia
automáticamente el upstream Nginx; ajuste ambos si separa servicios.

### Diagnóstico Cloudflare

```bash
cloudflared --version
curl -I http://localhost:8088/
docker compose --env-file .env ps
docker compose --env-file .env logs --tail=200 frontend backend
```

- `connection refused`: Nginx no está activo/puerto equivocado.
- 502: Nginx no alcanza backend; mire logs backend.
- página abre pero API falla: pruebe `/api/auth/me`; debe dar 401, no 404/502.
- túnel no conecta: revise salida a Internet/DNS/firewall; Cloudflare indica verificar salida al puerto 7844 para túneles administrados.
- CORS: use un solo hostname/proxy; no agregue `*` con autenticación.

Durante esta auditoría `cloudflared` no estaba instalado, por lo que la creación de una URL pública quedó **NO VERIFICADA**. El comando exacto para este proyecto es el mostrado con puerto 8088.

## 9. Problemas frecuentes del sistema

### `Required key SAGAB_* not found`

Falta `.env` o se ejecutó Compose sin `--env-file`. Copie `.env.example`, genere valores y repita.

### Backend en bucle o `password authentication failed`

El volumen puede haber sido creado con otro `SAGAB_DB_PASSWORD`. No borre el volumen. Conéctese como administrador, rote `sagab_app` de manera controlada o vuelva a usar el secreto correcto. En producción, restaure desde backup si no puede acreditar el estado.

### `Schema-validation: missing column/table`

El volumen no cumple el contrato esperado. No aplique scripts por intuición: conserve el volumen,
cree un backup y ejecute el preflight/Flyway documentado. Si el preflight rechaza la base, detenga
la actualización y diagnostique la versión exacta.

### Puerto ocupado

```bash
ss -ltnp | rg ':8080|:8088|:5173'
```

Detenga la instancia correcta o cambie un mapeo explícito. No mate procesos sin identificarlos.

### Frontend muestra pantalla antigua

Reconstruya `docker compose ... up --build -d`; haga recarga sin caché. Verifique que no esté abriendo Vite 5173 en vez de Nginx 8088.

### Archivo no descarga

Confirme autorización, enlace no vencido y volumen/storage. Genere una URL nueva desde la pantalla. No intente reutilizar tokens de descarga antiguos.

### No permite subir archivos

Revise primero el log del backend. Si aparece `AccessDeniedException` bajo `/app/data/uploads`, el volumen restaurado pertenece a `root` y la API —que corre como UID/GID `10001`— no puede escribir. Detenga la API, cambie únicamente el propietario del volumen de uploads a `10001:10001`, mantenga modo `0750` y vuelva a iniciarla. No aplique permisos globales `777`. Las instalaciones nuevas reciben estos permisos desde la imagen backend.

## 10. Backup, actualización y parada segura

Para una copia portable que incluya base y storage en una misma ventana:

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

Apruebe la copia solo después de `deploy/backup/restore-drill.sh` en una base aislada. En S3/R2
use un inventario versionado y pruebe también la recuperación real del proveedor. Después migre,
revise logs y smoke tests. Para detener localmente, use `docker compose down` sin `-v`. La ruta
completa de servidor está en `deploy/production/README.md`.
