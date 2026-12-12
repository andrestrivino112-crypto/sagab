# SAGAB — Sistema Avanzado de Gestión Académica Bellini

Implementación de la propuesta profesional (Triviño & Cifuentes, 2025) para la Unidad Educativa Particular Giovanni Bellini.

**Stack:** Java 17 + Spring Boot 3.5.16 · React 18 + Vite + Tailwind (shadcn/ui) · PostgreSQL 17

SAGAB 3 mantiene un **monolito modular en tres capas**: React → API Spring Boot → PostgreSQL. La organización Java es `modules/<funcionalidad>/<capa>` y las nuevas pantallas están en `frontend/src/features`. La explicación de arquitectura y SOLID está en [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md).

Las ampliaciones implementadas incluyen [evaluaciones y libro automático](docs/MODULO_EVALUACIONES.md), [pensiones, abonos y conciliación CSV](docs/AUTOMATIZACION_PENSIONES.md), [aulas privadas configurables](docs/AULAS_VIRTUALES.md) y [Worker de Cloudflare con API Java externa](docs/DESPLIEGUE_CLOUDFLARE.md). Consulte la [auditoría](docs/AUDITORIA_SAGAB.md) y la [evidencia de pruebas y pendientes](docs/PRUEBAS.md). JaaS, OCR, SMTP, S3 y publicación Cloudflare requieren configuración externa y no se declaran verificados sin credenciales.


La documentación auditada y consolidada está en [`docs/`](docs/): informe de seguridad,
manual de usuario, manual técnico, guía de aprendizaje, referencia del código, instalación y
checklist de desarrollo. Con Chromium instalado, `node docs/generar-documentacion.mjs` y
`node docs/generar-manual-usuario.mjs` regeneran cada HTML y su PDF A4 sin cabeceras locales.

La implementación y validación del Prompt Maestro — Parte 1 (calendario unificado, mensajes
institucionales, gestión de asignaciones y navegación protegida) está documentada en
[`docs/PARTE_1_IMPLEMENTACION.md`](docs/PARTE_1_IMPLEMENTACION.md).

La Parte 2 (ausencias/mensajes del docente, recursos reales, búsqueda depurada y seguimiento
DECE) está documentada en [`docs/PARTE_2_IMPLEMENTACION.md`](docs/PARTE_2_IMPLEMENTACION.md).

```
sagab/
├── database/    Scripts SQL (esquema, índices, auditoría, roles, datos de prueba)
├── backend/     API REST Spring Boot (JWT, RBAC, auditoría)
└── frontend/    SPA React (módulos funcionales + cliente HTTP src/api)
```

---

El acceso y el escritorio estudiantil cuentan con capturas de escritorio y móvil y pruebas de navegación por rol. [Ver el campus y sus pruebas](docs/PRUEBAS.md#campus-accesos-y-permisos)

## Arranque completo con Docker

Con Docker y Docker Compose instalados, primero se crean secretos locales fuera de Git y luego se
levanta la instalación:

```bash
cp .env.example .env
# Edite .env y genere valores con: openssl rand -base64 48
docker compose --env-file .env up --build -d
```

La aplicación queda disponible en <http://localhost:8088>. En el primer arranque se crea el
legado verificado v36; una tarea separada aprovisiona roles mínimos y Flyway aplica V37–V47 antes
de permitir que arranque la API. En volúmenes existentes, el preflight se niega a migrar una base
parcial o desconocida. PostgreSQL no publica puerto y las superficies HTTP quedan solo en loopback
(`8088` web y `8080` API). No publique datos o cuentas de demostración.

V37 desactiva las credenciales administrativas históricas conocidas. Para crear la primera cuenta
local propia use `deploy/database/bootstrap-admin-local.sh` con nombre, usuario y correo reales;
el flujo entrega un token de activación de un solo uso. Consulte
[`docs/como-ejecutar-sagab.md`](docs/como-ejecutar-sagab.md) para los pasos exactos.

Para apagar los servicios sin borrar la base:

```bash
docker compose --env-file .env down
```

---

## 1. Base de datos (PostgreSQL 17)

```bash
bash database/setup_db.sh
```

`database/setup_db.sh` construye únicamente el legado v36 en una base vacía. No es una ruta de
actualización ni deja por sí solo una instalación comercial utilizable: el backend no debe
arrancar hasta provisionar roles, baselinar explícitamente y aplicar Flyway V37–V47. No vuelva a
ejecutar el inicializador completo sobre una base existente ni aplique scripts sueltos por número.
Para operación manual siga [el runbook de base de datos](docs/runbook-base-datos-produccion.md);
para servidor use [el despliegue comercial](deploy/production/README.md).

### Diseño de seguridad en la BD (defensa en profundidad)

| Capa | Mecanismo |
|---|---|
| Roles de conexión | `sagab_owner` es NOLOGIN; Flyway usa temporalmente `sagab_migrator`; `sagab_app` no tiene DDL. `sagab_auditor`, `sagab_readonly` y `sagab_backup` son grupos NOLOGIN; reportería empieza sin acceso directo a PII. |
| RBAC de aplicación | Tablas `rol`, `permiso`, `rol_permiso`, `usuario_rol` con la matriz de la sección 17 del proyecto **+ rol AUDITOR**. |
| Auditoría inmutable | Triggers `AFTER INSERT/UPDATE/DELETE`, JSON con allowlist por tabla, actor real de sesión y bloqueo de cambios. Hashes, cédulas, salud, contacto y otras PII no aprobadas quedan fuera de nuevos JSON. |
| Particionamiento | `auditoria.registro_cambio` se mantiene para el mes actual y los tres siguientes; la tarea alerta y rescata filas de la partición `DEFAULT`. |
| Índices | PK/UNIQUE + índices compuestos y **parciales** (p. ej. solo `promedio < 7`, solo obligaciones `PENDIENTE/VENCIDO`) y GIN `pg_trgm` para búsqueda instantánea de estudiantes. |
| Integridad | CHECKs de rango 1–10 en notas, `promedio` como **columna generada** (tarea 20 % + clase 20 % + examen 60 %), UNIQUE por (estudiante, asignación, parcial) y por (estudiante, fecha) en asistencia. |

### ¿Cómo sabe la BD *quién* hizo el cambio?

El backend, al inicio de cada transacción, ejecuta
`SELECT set_config('sagab.usuario_app', '<email>', true)` (ver `AuditoriaContextAspect`).
Los triggers leen ese valor con `current_setting`, de modo que la bitácora registra al usuario real de la aplicación aunque todas las conexiones usen el rol `sagab_app`.

---

## 2. Backend (Spring Boot)

```bash
cd backend
export SAGAB_DB_PASSWORD='...'          # contraseña de sagab_app
export SAGAB_JWT_SECRET='<48+ caracteres aleatorios>'   # openssl rand -base64 48
mvn spring-boot:run                      # http://localhost:8080
```

### Seguridad implementada (RNF-03, LOPDP)

- **JWT HS256 mínimo** de 15 min por defecto (`sub`, `auth_version`, emisor, audiencia, `jti` y tiempos); roles y estado se cargan de PostgreSQL en cada petición autenticada.
- **BCrypt fuerza 12** para contraseñas; el hash jamás sale en DTOs ni queda en la auditoría (el trigger lo elimina del JSONB).
- **Bloqueo por fuerza bruta:** 5 intentos fallidos → cuenta bloqueada 15 min; todo intento queda en `auditoria.evento_seguridad`.
- **Activación y recuperación de un uso:** tokens aleatorios de 256 bits, solo SHA-256 en base, vencimiento y respuesta pública uniforme.
- **Mensajes de error genéricos** (no se revela si un email existe) y sin stacktraces al cliente.
- **CORS** restringido al origen del frontend; cabeceras HSTS y X-Frame-Options DENY.
- **Autorización en dos niveles:** rutas (`SecurityFilterChain`) + métodos (`@PreAuthorize`).
- `ddl-auto: validate`: Hibernate nunca modifica el esquema; los scripts SQL son la única fuente de verdad.

### Endpoints principales

| Método | Ruta | Roles |
|---|---|---|
| POST | `/api/auth/login` | público |
| POST | `/api/calificaciones` (ingreso masivo) | DOCENTE, ADMIN |
| GET | `/api/calificaciones/asignacion/{id}/parcial/{p}` | DOCENTE, ADMIN |
| POST | `/api/asistencia` (registro diario + alertas DECE) | DOCENTE, ADMIN |
| GET | `/api/asistencia/paralelo/{id}` | DOCENTE, ADMIN |
| GET | `/api/calendario?desde=…&hasta=…` | todos los roles autenticados |
| POST/PUT/DELETE | `/api/calendario` | ADMIN |
| POST | `/api/mensajes/institucionales` | ADMIN |
| GET/POST/PUT/DELETE | `/api/asignaciones` | ADMIN; `/mias` también DOCENTE |
| GET/POST/PUT/DELETE | `/api/dece/seguimientos` | DECE |
| POST/GET | `/api/dece/seguimientos/{id}/mensajes` | DECE |
| GET | `/api/auditoria/cambios` · `/eventos` · `/historial/{tabla}/{id}` | **AUDITOR**, ADMIN |

### Almacenamiento de archivos

- Sin variables S3, SAGAB usa almacenamiento local real en `./data/uploads`.
- En producción local, monte `SAGAB_STORAGE_LOCAL_DIR` sobre un volumen persistente.
- Por defecto, los enlaces firmados usan una ruta relativa al mismo origen del frontend; esto
  funciona tanto en localhost como detrás de un proxy o túnel. Configure `SAGAB_PUBLIC_API_URL`
  únicamente si frontend y backend se publican en orígenes distintos.
- Para S3/R2 defina el conjunto completo `SAGAB_S3_ENDPOINT`, `SAGAB_S3_REGION`,
  `SAGAB_S3_BUCKET`, `SAGAB_S3_ACCESS_KEY` y `SAGAB_S3_SECRET_KEY`.
- Una configuración S3 parcial se rechaza expresamente para evitar una caída silenciosa a disco.

### Generar el hash BCrypt para los usuarios semilla

```java
System.out.println(new BCryptPasswordEncoder(12).encode("TuContraseñaSegura123"));
```
Reemplazar los hashes de `database/05_datos_prueba.sql` con el resultado.

---

## 3. Frontend (React + Vite)

```bash
cd frontend
cp .env.example .env       # ajustar VITE_API_URL si aplica
pnpm install               # o npm install
pnpm dev                   # http://localhost:5173
```

La capa `src/api/` conecta la SPA con el backend:

- `client.ts` — fetch central con JWT en `sessionStorage`, manejo de 401 y errores uniformes.
- `auth.ts` — `login()` / `logout()` contra `/api/auth/login`; devuelve nombre, roles y bandera `debeCambiarClave`.
- `sagab.ts` — servicios tipados de matrícula, calificaciones, asistencia, deberes, recursos,
  calendario, asignaciones, mensajería, pagos, notificaciones y auditoría.

`App.tsx` ya usa autenticación real, reconstruye una sesión válida al recargar, aplica permisos
por rol y carga las vistas principales de forma diferida.

Antes de publicar un cambio del frontend ejecute la misma puerta que usa CI:

```bash
cd frontend
npm run type-check
npm run lint
npm run test:super-admin
npm run build
npm audit --audit-level=high
```

---

## 4. Despliegue comercial

La ruta soportada está en [`deploy/production/README.md`](deploy/production/README.md): imágenes
inmutables por digest, secretos en archivos `0600`, Flyway one-shot, onboarding sin catálogo
institucional embebido, cuenta administradora de activación única, contenedores sin root,
healthchecks, redes aisladas, backup/restore y Cloudflare Tunnel administrado. Cada institución
requiere stack, base, bucket, dominio y secretos independientes; el esquema no está aprobado para
un SaaS multitenant compartido.

No publique la instalación hasta completar dominio/HTTPS, SMTP real, storage privado versionado,
PITR, monitoreo, prueba de carga, política LOPDP/retención y canal privado de seguridad. Un Quick
Tunnel es exclusivamente para demostración sin datos reales.


## Aceptación SAGAB 3 con datos sintéticos

```bash
python3 scripts/start-sagab3-review.py
python3 scripts/verify-sagab3.py
cd frontend
npm run test:sagab3-browser
```

Se usa exclusivamente el proyecto Docker `sagab3-review`, con secretos efímeros en `/tmp` y DB sin puerto publicado. La aceptación se niega a preparar fixtures si hay cuentas activas ajenas a los datos sintéticos. Si el host filtra su bridge Docker, el relay HTTP local y los comandos alternativos están documentados en [PRUEBAS.md](docs/PRUEBAS.md). No ejecutar fixtures contra una institución real.
