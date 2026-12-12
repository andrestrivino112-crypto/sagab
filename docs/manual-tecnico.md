# Manual Técnico de SAGAB

## 1. Introducción

SAGAB es una aplicación web académica monolítica modular: SPA, API REST y PostgreSQL. Este documento describe el arquitectura vigente y ampliaciones al 05-11-2026. Las decisiones esenciales son autorización doble (rol + propiedad), esquema gobernado por SQL, JWT revocable por versión y archivos privados mediante enlaces temporales.

## 2. Arquitectura

```mermaid
flowchart TB
  Browser[React SPA] -->|HTTPS /api| Proxy[Nginx]
  Proxy --> API[Spring MVC]
  API --> Sec[SecurityFilterChain + JwtAuthFilter]
  Sec --> Ctrl[Controllers / DTO]
  Ctrl --> Svc[Services transaccionales]
  Svc --> Repo[Spring Data JPA]
  Repo --> DB[(PostgreSQL sagab)]
  DB --> Audit[(auditoria)]
  Svc --> Storage[disco privado o S3/R2]
```

Nginx sirve la SPA y proxifica `/api`. Esto mantiene un solo origen, simplifica CORS y permite que los enlaces locales relativos funcionen detrás de un túnel.

## 3. Tecnologías

| Capa | Tecnología verificada |
| --- | --- |
| Runtime backend | Java 17; Spring Boot 3.5.16; Spring Security/JPA/Validation |
| Persistencia | PostgreSQL 17; Hibernate 6; HikariCP |
| Frontend | React 18, TypeScript, Vite 6.4.5, React Router DOM 7.18.2 |
| UI | Tailwind utilitario, Lucide, Recharts, jsPDF/html2canvas |
| Infra | Docker Compose, Nginx 1.30.4 Alpine |
| Pruebas | JUnit 5, Mockito, MockMvc, Node test runner, TypeScript |

## 4. Estructura completa del proyecto

```text
backend/   pom.xml, Dockerfile, src/main/java/.../{config,security,shared,modules/<funcionalidad>/<capa>}
database/  esquema, índices, auditoría, módulos, migraciones y semillas opcionales
deploy/    inicializador PostgreSQL para Docker
frontend/  package.json, Vite, Nginx, src/{api,app,features,styles}
docs/      manuales, auditoría, referencia, guías y PDF
compose.yaml  topología local integrada
```

## 5. Frontend

`main.tsx` monta `App.tsx`; `AuthenticatedApp.tsx` construye el layout y resuelve rutas/pantallas por rol. `src/api/client.ts` centraliza headers, JSON/FormData, errores y token en `sessionStorage`. Las vistas se cargan con `lazy` y fallback. El estado de clase del docente se comparte mediante `contextoDocente.ts`/`useAsignaciones`.

## 6. Backend

El paquete raíz es `ec.edu.bellini.sagab`. Un controller traduce HTTP; un DTO define contrato/validación; un service aplica negocio, autorización y transacción; un repository expresa consultas; un model mapea el esquema. La excepción se normaliza en `GlobalExceptionHandler`.

## 7. Base de datos

Los esquemas son `sagab` (negocio) y `auditoria`. Dominios principales: usuario/rol, estudiante/representante/docente, catálogo/asignación, calificación/tarea/entrega, asistencia, finanzas, recursos, calendario/mensajes/notificaciones y DECE. Hay FK, unique y checks que complementan la validación Java.

## 8. API

La API usa JSON UTF-8 bajo `/api`; uploads son multipart y PDFs/descargas son binarios. No existe OpenAPI generado. El inventario mantenible está en [referencia-codigo.md](referencia-codigo.md). La respuesta de error común contiene `mensaje` sin stacktrace.

## 9. Autenticación

```mermaid
sequenceDiagram
  participant B as Navegador
  participant A as AuthController
  participant S as AuthService
  participant D as PostgreSQL
  B->>A: POST /api/auth/login
  A->>S: usuario, clave, IP, agente
  S->>D: SELECT usuario FOR UPDATE
  S->>S: estado + bloqueo + BCrypt
  S->>D: actualiza acceso/intentos + evento
  S-->>B: JWT mínimo + perfil/roles ordenados
  B->>A: GET /api/auth/me (Bearer)
  A->>D: JwtAuthFilter valida usuario/auth_version
```

El JWT HS256 dura 15 minutos por defecto y contiene solo identidad técnica (`sub`),
`auth_version`, emisor, audiencia, `jti` y tiempos. No transporta email, nombre ni roles. El filtro
valida firma/claims, carga la cuenta, comprueba que siga activa y consulta los roles actuales en
PostgreSQL. Un cambio sensible incrementa la versión y revoca tokens persistidos.

## 10. Autorización

La primera barrera es `SecurityConfig`/`@PreAuthorize`. La segunda está en services: `EstudianteService.esPropio`, `AsignacionDocenteService.exigirDueñoDeAsignacion` y chequeos de entidad. Para endpoints por ID, esta segunda barrera evita IDOR aun si el rol general es correcto.

## 11. Roles

`SUPER_ADMIN`, `ADMIN`, `AUDITOR`, `DECE`, `DOCENTE`, `REPRESENTANTE`, `ESTUDIANTE`. `AuthService` los ordena con esa prioridad. SUPER_ADMIN hereda la matriz administrativa y añade gestión de cuentas; las reglas de seguridad no dependen de `roles[0]` en backend.

```mermaid
flowchart LR
  SA[SUPER_ADMIN] --> SEC[Secretaría + cuentas]
  AD[ADMIN] --> SEC2[Secretaría]
  DO[DOCENTE] --> CL[Clases asignadas]
  DE[DECE] --> SG[Seguimiento]
  AU[AUDITOR] --> BI[Bitácora lectura]
  RE[REPRESENTANTE] --> PR[Representados]
  ES[ESTUDIANTE] --> YO[Datos propios]
```

## 12. Seguridad

- BCrypt costo 12; secretos obligatorios por entorno.
- Las contraseñas creadas por activación, recuperación o cambio deben tener entre 8 y 64 caracteres; la política rechaza valores comunes, repetitivos o basados en usuario, correo, nombre o documento.
- Bloqueo por intentos, mensajes genéricos, auditoría de login.
- JWT con `auth_version`, CORS restringido y headers Nginx.
- SQL parametrizado/JPA; no hay concatenación de input a SQL.
- Upload por firma/contenido, tamaño y catálogo; descarga opaca HMAC.
- Las altas de matrícula crean una cuenta `ESTUDIANTE` inactiva con `debe_cambiar_clave=true` y un hash aleatorio inutilizable. La activación usa un token opaco, de un solo uso y con vencimiento; la cédula nunca se deriva ni se guarda como contraseña.
- `ADMIN_LINK` devuelve el enlace una sola vez en respuestas `no-store` para desarrollo/demostración. `EMAIL` lo entrega por SMTP y no lo incluye en la respuesta. `BOTH` envía el correo y conserva el enlace administrativo como respaldo. En una matrícula, el correo contiene código `EST-…`, usuario y enlace; producción fuerza `EMAIL`.
- Puertos ligados a loopback; PostgreSQL sin `ports`.
- Activación/recuperación con token aleatorio de 256 bits, SHA-256 persistido, un solo uso y
  vencimiento configurable; respuesta pública uniforme y límite en memoria por instancia.
- Riesgos externos: rate limit distribuido en el borde, política de retención aprobada, monitoreo
  y prueba SMTP real.

## 13. Manejo de errores

`GlobalExceptionHandler` convierte validación/argumentos a 400, credenciales/bloqueos a 401 genérico, acceso a 403, ausencia a 404, conflictos de integridad a 409 y fallos no previstos a 500 sin detalle interno. Los services deben lanzar excepciones semánticas; no construir respuestas HTTP.

## 14. Logs

Spring, Security, web e Hibernate están en INFO. `EventoSeguridadService` persiste eventos relevantes. Nunca suba niveles globales a DEBUG en producción sin filtros: SQL/requests pueden contener datos personales. Centralice logs, rote, controle acceso y redacte JWT, cookies y cuerpos.

## 15. Configuración

`application.yml` usa placeholders; `vite.config.ts` controla desarrollo/proxy; `nginx.conf` controla producción integrada; `compose.yaml` orquesta. `ddl-auto=validate` obliga a que SQL y entidades coincidan al arrancar.

## 16. Variables de entorno

| Variable | Obligatoria | Uso |
| --- | --- | --- |
| `SAGAB_POSTGRES_PASSWORD` | Docker | superusuario interno del contenedor |
| `SAGAB_DB_PASSWORD` | sí | rol mínimo `sagab_app`; el init lo rota |
| `SAGAB_DB_MIGRATOR_PASSWORD` | Docker/migración | login temporal `sagab_migrator`; distinto de postgres/app |
| `SAGAB_JWT_SECRET` | sí | HMAC, mínimo 32 bytes aleatorios |
| `SAGAB_DOWNLOAD_SIGNING_SECRET` | producción | HMAC separado para descargas locales |
| `SAGAB_CORS` | despliegue | origen exacto del frontend |
| `SAGAB_PUBLIC_URL` | despliegue | origen usado en enlaces de activación/recuperación |
| `SAGAB_INVITATION_DELIVERY` | sí por entorno | `ADMIN_LINK`, `EMAIL` o `BOTH`; producción obliga `EMAIL` |
| `SAGAB_DB_HOST/PORT/NAME/USER` | según entorno | conexión JDBC |
| `SAGAB_STORAGE_LOCAL_DIR` | no | storage local persistente |
| `SAGAB_S3_ENDPOINT/REGION/BUCKET/ACCESS_KEY/SECRET_KEY` | conjunto completo | S3/R2 privado |
| `SAGAB_PUBLIC_API_URL` | solo orígenes separados | base de enlaces firmados |
| `SAGAB_UPLOAD_MAX_MB*` | no | límites por categoría |
| `SAGAB_SMTP_*` | producción | entrega de activaciones/recuperaciones; opcional solo en desarrollo |
| `SAGAB_INVITATION_ACTIVATION_HOURS` / `SAGAB_INVITATION_RECOVERY_MINUTES` | no | vigencia; 24 h y 30 min por defecto |

## 17. Dependencias

Maven hereda versiones del BOM Spring Boot. npm fija resolución reproducible en `package-lock.json`. No edite lockfiles a mano. ExcelJS y `@fontsource/inter` se retiraron por no uso. Recharts 2 está deprecado upstream, pero migrar a 3 es una tarea funcional que debe probar gráficos.

## 18. Build

```bash
cd backend && mvn clean package
cd frontend && npm ci && npm run build
docker compose --env-file .env build
```

El Dockerfile backend compila con Maven/Java 17 y ejecuta JRE 17. El frontend compila con Node 22 y copia `dist` a Nginx.

El backend genera `target/sagab-backend-1.0.0.war`, ejecutable con `java -jar`. El archivo incluye la plantilla JSP/JSTL de evaluación para imprimir. El frontend tiene su propio build Vite.

## 19. Desarrollo local

Use PostgreSQL local o Docker solo para base; exporte DB/JWT; ejecute `mvn spring-boot:run`. En otra terminal: `cd frontend && npm ci && npm run dev`. Vite usa 5173 y API 8080. Consulte [como-ejecutar-sagab.md](como-ejecutar-sagab.md).

## 20. Producción

No use Quick Tunnel como producción. Use secretos de un gestor, TLS/Cloudflare Access, R2/S3 o volumen con backup, Postgres administrado/protegido, monitoreo, rate limiting, backups cifrados y procedimiento de rollback. Fije imágenes por digest y aplique parches regularmente.

## 21. PostgreSQL

La aplicación se conecta como `sagab_app`, con CRUD de negocio y acceso acotado a auditoría. `sagab_auditor` y `sagab_readonly` son roles auxiliares. El superusuario solo inicializa/administra. La zona de negocio es America/Guayaquil; Hibernate configura JDBC en esa zona.

## 22. Migraciones

Los scripts legados 01–36 se ejecutan en el orden explícito de `init-db.sh` y quedan congelados por
`database/legacy-manifest.sha256`. Una instalación verificada se baselina en 36; Flyway aplica las
migraciones aditivas V37–V48 como `sagab_migrator`, mientras `sagab_owner` permanece NOLOGIN y la
aplicación conserva `ddl-auto=validate`. Nunca modifique una migración aplicada, habilite
`baselineOnMigrate` en producción ni use `flyway repair` sin investigar el checksum.

V42 hace permanentes las cuentas `SUPER_ADMIN`: ni la API ni el rol aplicativo pueden
desactivarlas, eliminarlas o retirarles el rol. El bloqueo temporal por intentos fallidos se
mantiene porque protege contra fuerza bruta y se libera automáticamente. Las semillas históricas
no se reactivan con sus hashes conocidos; en un entorno local se rotan y reciben enlaces opacos
de un solo uso mediante `deploy/database/reactivate-legacy-super-admins-local.sh`.

## 23. Endpoints

Familias: `/api/auth`, `/estudiantes`, `/v1/matriculas`, `/v1/paralelos`, `/soap`, `/personal`, `/asignaciones`, `/calificaciones`, `/asistencia`, `/tareas`, `/recursos-academicos`, `/calendario`, `/mensajes`, `/notificaciones`, `/finanzas`, `/dece/seguimientos`, `/auditoria`, `/dashboard`, `/super-admin` y `/storage`. Controllers documentan método/rol; la referencia agrupa los flujos.

## 24. Modelos

Las 28 entidades JPA reflejan tablas/vistas de uso. Relaciones lazy evitan cargas masivas, pero todo DTO debe resolverse dentro de una transacción o con `@EntityGraph`. No exponga entidades directamente. Enums PostgreSQL usan `PostgreSQLEnumJdbcType` cuando aplica.

## 25. DTO

Los módulos agrupan los records de entrada en `dto/request` y los de salida en `dto/response`. Jakarta Validation limita null, longitud, rango, patrón, fecha y colección. Añadir un campo exige revisar: DTO request/response, controller, service, frontend type/API/form, columna/constraint y pruebas.

## 26. Servicios

Hay 27 services. Centrales: `AuthService`, `EstudianteService`, `AsignacionDocenteService`, `MatriculaService`, `TareaService`, `CalificacionService`, `AsistenciaService`, `FinanzasService`, `StorageService`, `NotificacionService`, `CalendarioService`, `SeguimientoDeceService` y `SuperAdminService`. El límite transaccional pertenece aquí.

## 27. Repositorios

La persistencia combina repositorios Spring Data, el mapper MyBatis de matrículas y JDBC parametrizado para reportes. Use métodos derivados para filtros simples, JPQL con fetch para grafos y native query para agregados PostgreSQL justificados. Proyecciones reducen columnas de dashboards/reportes. Revise plan con `EXPLAIN (ANALYZE, BUFFERS)` sobre datos representativos antes de crear un índice.

## 28. Componentes frontend

`Sidebar`, `TopBar`, `Modal`, `Btn`, `Badge`, `EmptyState`, `FileUpload`, `KpiCard`, `ClaseActivaDocente` y paneles comparten UX. Las vistas de `src/app/views` representan módulos. `useAsignaciones` y `useDebouncedSearch` resuelven patrones de datos recurrentes.

## 29. Comunicación frontend/backend

```mermaid
sequenceDiagram
  participant R as Vista React
  participant C as api/client.ts
  participant N as Nginx
  participant J as JwtAuthFilter
  participant S as Service
  participant P as PostgreSQL
  R->>C: función tipada
  C->>N: fetch /api + Bearer
  N->>J: proxy
  J->>S: Authentication
  S->>P: transacción/consulta
  P-->>S: entidad/proyección
  S-->>R: DTO JSON o binario
```

## 30. Flujo de autenticación

El token se guarda en `sessionStorage`, por lo que sobrevive recargas de pestaña pero no se comparte entre perfiles. `me()` reconstruye nombre/roles. Un 401 limpia sesión. Como el token es accesible a JavaScript, la defensa XSS (sin HTML arbitrario, CSP, sanitización) es crítica.

## 31. Flujo de una petición HTTP

Nginx → CORS/security chain → JWT filter → controller/validation → method security → service/propiedad → `AuditoriaContextAspect`/transacción → repository → PostgreSQL → DTO → handler de error o respuesta.

## 32. Manejo de errores en frontend

`ApiError` presenta el mensaje seguro del backend. Cada vista debe representar carga, error, vacío y éxito. No silencie `Promise` rechazada; los effects usan bandera de vigencia/cleanup cuando una respuesta puede llegar tarde.

## 33. Auditoría

`AuditoriaContextAspect` escribe usuario/IP en settings locales de PostgreSQL. Triggers crean JSONB antes/después y columnas modificadas. `hash_password`, cédula y cédula del representante se redactan en la función vigente. La bitácora es inmutable para el rol de aplicación y se particiona por fecha.

## 34. Seguridad de archivos

`FileValidationService` valida bytes, no solo MIME/extensión. `StorageService` normaliza claves, impide traversal y firma URLs breves. El controller local y presign S3 fuerzan binario/attachment. Al añadir un formato, agregue magic bytes/parse seguro, test positivo, test de extensión falsa y revise su riesgo activo.

La imagen backend crea `/app/data/uploads` con propietario `10001:10001` y modo `0750` antes de abandonar privilegios. El volumen local debe conservar ese propietario; si se restaura desde una copia, corrija la propiedad antes de arrancar la API. Un volumen `root:root` provoca `AccessDeniedException` en deberes, comprobantes y recursos.

## 35. Rendimiento

La mayoría de vistas se carga de forma diferida. Se corrigieron consultas por alumno/autor. Riesgos: chunk grande de dashboard, generación de PDF en cliente, agregados sobre crecimiento anual y auditoría. Paginar todo listado no acotado y monitorear Hikari/queries antes de escalar réplicas.

## 36. Pruebas

La suite del backend registra 180 pruebas correctas y 2 integraciones opcionales omitidas. La aceptación HTTP de matrículas y evaluaciones se ejecutó con datos sintéticos en PostgreSQL 17.10 y 18.6. Type-check, ESLint sin advertencias, 18 contratos de SUPER_ADMIN, 5 pruebas del Worker y build pasan. La aceptación SAGAB 3 usa PostgreSQL real, API y Chromium para evaluaciones, desconexión, permisos, pagos y aulas; se aplicaron V43–V47 y se ensayó restauración PostgreSQL sintética. `npm audit` reporta cero vulnerabilidades. El escaneo Trivy de las imágenes nuevas está **NO VERIFICADO**; no trasladar resultados de releases previos a estas imágenes. Los comandos, resultados y límites están en [PRUEBAS.md](PRUEBAS.md).

## 37. Despliegue

```mermaid
flowchart LR
  Git[Repositorio] --> Build[Docker build]
  Env[.env / secretos] --> Compose[Compose]
  Build --> Compose
  Compose --> DB[(PostgreSQL sin puerto)]
  Compose --> API[API 127.0.0.1:8080]
  Compose --> Web[Web 127.0.0.1:8088]
  Web --> Tunnel[Cloudflare opcional]
```

## 38. Cloudflare

Se expone Nginx `http://localhost:8088`, no API ni DB. Desarrollo: `cloudflared tunnel --url http://localhost:8088`. Producción: túnel nombrado/administrado, DNS, Access y políticas. El binario no estaba instalado durante la auditoría; el arranque real del túnel es **NO VERIFICADO**.

## 39. Mantenimiento

Semanal: revisar logs, espacio, backups y avisos. Mensual: restaurar muestra, crear/verificar partición de auditoría, actualizar parches y `npm audit`. Por período: archivar, validar catálogos/asignaciones y capacidad. Registre cambios y responsables.

## 40. Solución de problemas

- Backend no inicia: variables requeridas, `docker compose logs backend`, migración/constraint y conexión.
- `Schema-validation` falla: falta script o entidad/columna no coincide.
- 401: token vencido, secreto cambió, cuenta/version/estado cambió.
- 403: rol/propiedad; no desactive seguridad.
- Upload falla: límite/magic bytes/volumen.
- 502 en Nginx: backend no está listo o nombre de servicio incorrecto.
- Quick Tunnel falla: `cloudflared` ausente o 8088 no responde localmente.

## 41. Cómo agregar una nueva funcionalidad

Escriba actor/reglas/datos; modele migración y constraints; cree entidad/repository/service; declare DTO/controller/seguridad; agregue API/tipo/vista; pruebe rol propio/ajeno, validación y concurrencia; actualice RF/documentación y build Docker.

## 42. Cómo agregar un nuevo endpoint

Use ruta consistente bajo `/api`, DTO validado, `@PreAuthorize`, `Authentication` si hay pertenencia, service transaccional, código HTTP correcto y test MockMvc/service. No devuelva entity ni stacktrace.

## 43. Cómo modificar una tabla

Cree migración aditiva siguiente; incluya backfill antes de `NOT NULL`, constraint/índice con nombre, idempotencia razonable y rollback operativo. Actualice entidad/DTO/query/test. Pruebe en copia y base limpia; nunca confíe en Hibernate para DDL.

## 44. Cómo modificar un componente

Localice rutas/roles/props/API; preserve loading/error/empty, accesibilidad y responsive; evite estado duplicado; ejecute typecheck/build y pruebe teclado/móvil. Si cambia contrato, modifique backend en el mismo cambio.

## 45. Cómo modificar roles/permisos

Actualice catálogo/matriz mediante migración, `SecurityConfig`, annotations, ownership, `RolSistema`, navegación/routing y pruebas. Un ítem oculto no es seguridad. Revise multirol y prioridad estable.

## 46. Cómo actualizar dependencias

Lea changelog/advisories oficiales, cambie una familia a la vez, regenere lock con npm/Maven, ejecute suite/build/Docker y audite. No use `--force` sin evaluar breaking changes. Mantenga Java 17 mientras el despliegue lo requiera.

## 47. Cómo hacer backup

Use `deploy/backup/backup.sh` con un login nominal miembro de `sagab_backup`, `PGPASSFILE` modo
`600`, escrituras detenidas, destino dedicado, cifrado age y storage local o inventario S3/R2. El
script produce dump custom, catálogo, conteos, checksums y manifest; no incluya claves en argv o
historial. Para RPO menor que el intervalo del dump, añada PITR/WAL del proveedor.

## 48. Cómo restaurar

En un cluster aislado con los seis roles SAGAB provisionados:

```bash
export SAGAB_RESTORE_ARCHIVE='/ruta/absoluta/sagab-fecha.tar.age'
export SAGAB_BACKUP_AGE_IDENTITY='/ruta/privada/identity.txt'
export PGUSER='<operador_restore>'
export PGPASSFILE='/ruta/privada/pgpass'
bash deploy/backup/restore-drill.sh
```

El ensayo automatizado aislado valida checksum, rutas seguras, owners/ACL, Flyway V42, constraints,
triggers, pagos, PII nueva, particiones, conteos y SHA-256 de storage. La recuperación institucional
real del proveedor, el bucket y los RPO/RTO siguen pendientes hasta ejecutarse en su infraestructura.

## 49. Checklist antes de producción

- Secretos únicos en gestor; cuentas bootstrap rotadas; no datos demo.
- Dominio/TLS/túnel administrado + Access/rate limit.
- PostgreSQL privado, mínimo privilegio, cifrado y parches.
- Backup y restore ensayados; storage incluido.
- Auditoría/retención/privacidad aprobadas; logs/alertas/healthcheck.
- Suite, build, migración limpia, smoke y rollback aprobados.

## 50. Checklist antes de modificar código

- `git status`, rama y respaldo.
- Leer flujo completo y reglas/RF.
- Identificar contrato DB/API/UI y autorizaciones.
- Escribir/reproducir test del bug.
- Cambio mínimo, segunda revisión, suite/build/audit.
- Actualizar documentación y enumerar lo no verificado.

## Requerimientos no funcionales reales

| RNF | Estado | Evidencia / futuro |
| --- | --- | --- |
| Seguridad | Implementado en aplicación | JWT mínimo/BCrypt/RBAC/ownership/headers/tokens de un uso/rate limit local; falta borde distribuido y prueba operativa |
| Integridad | Implementado | constraints, transacciones, locks, `ddl-auto=validate` |
| Auditoría | Implementado con deuda externa | allowlist, actor real, triggers inmutables y evaluación de retención; falta aprobar plazos/purga institucional |
| Rendimiento | Parcial | lazy chunks, índices, batches; medir dashboard/reportes a escala |
| Disponibilidad | Parcial | healthchecks/restart y rollback existen; falta HA, monitor externo y SLO |
| Mantenibilidad | Implementado con deuda | Flyway/CI/capas/tests/docs/ESLint; falta disciplina de releases en el repositorio remoto |
| Usabilidad | Implementado | feedback, responsive y navegación por rol; falta prueba formal con usuarios |
| Accesibilidad | Parcial | labels/foco/ARIA presentes; falta axe/WCAG auditada |
| Compatibilidad | Verificado parcialmente | Chromium/build moderno; matriz de navegadores no automatizada |
| Escalabilidad | Parcial | API stateless y S3 opcional; DB/auditoría siguen siendo cuello central |
| Privacidad | Parcial | ownership, minimización y legal hold técnico; falta política/DPIA/DPD institucional |
| Despliegue | Candidato técnico | perfil endurecido y aceptación aislada; publicación condicionada a túnel, secretos, SMTP/S3/PITR, monitoreo y pruebas reales |


## Ampliación SAGAB 3 — noviembre de 2026

El backend se organiza por módulos funcionales; los nombres HTTP y el esquema heredado permanecen compatibles. Consulte [ARQUITECTURA.md](ARQUITECTURA.md) para el diagrama y la aplicación concreta y limitada de SOLID. Los módulos nuevos son evaluaciones interactivas, automatización de pensiones y aulas virtuales privadas; los servicios transversales de almacenamiento, auditoría y seguridad conservan sus controles.

Flyway incorpora V43 (evaluaciones), V44 (pensiones/conciliación), V45 (aulas), V46 (colas y zona de particiones de auditoría) y V47 (trabajos financieros). La zona de presentación/reglas es America/Guayaquil; los instantes mantienen offset. V46 respeta los límites históricos UTC o Guayaquil de las particiones y fija esa zona en sus funciones para evitar solapamientos al ejecutarse desde JDBC. No mueve ni elimina registros.

Los detalles y contratos están en [evaluaciones](MODULO_EVALUACIONES.md), [finanzas](AUTOMATIZACION_PENSIONES.md), [aulas](AULAS_VIRTUALES.md) y [despliegue Cloudflare](DESPLIEGUE_CLOUDFLARE.md). Se conserva HashRouter (`/#/evaluaciones`, `/#/aulas-virtuales`) y el cliente HTTP común. El perfil `production` activa logs JSON ECS. La imagen comprueba `/actuator/health/readiness` en el puerto interno 9090; DB y gestión no se publican. Las pruebas y limitaciones reales están en [PRUEBAS.md](PRUEBAS.md).

## Requisitos de CRUD, validación y SOAP — diciembre de 2026

- **Rutas:** la matrícula se expone en `/api/v1/matriculas` (POST 201 con `Location`, GET de lista y por id, PUT, DELETE 204) y los paralelos en `/api/v1/paralelos`.
- **Errores:** `@RestControllerAdvice` responde `ApiError`: 400 con error por campo, 401, 403, 404 y 409 para duplicados (`UNIQUE`/`CHECK`).
- **V48:** claves `BIGINT GENERATED ALWAYS AS IDENTITY`, columna `estudiante.origen` (`SAGAB`, `CSV`, `SOAP_EXTERNO`) y restricciones `CHECK` creadas como `NOT VALID`, que se aplican a filas nuevas o modificadas sin reescribir las existentes.
- **Formularios:** React Hook Form + Zod; las reglas compartidas están en `frontend/src/forms/reglas.ts` y el envío se deshabilita mientras haya errores.
- **SOAP:** `consultarMatricula`, `importarMatriculas` y `cargarMatriculasMasivas`; las entradas inválidas responden SOAP Fault. El sistema externo está en [`externo/`](../externo/README.md).
- **Entregables:** [`bd.sql`](../bd.sql) (equivale a V36 + V37–V48 con semilla ficticia), [diagrama ER](er/modelo-er-completo.pdf) y [colección](coleccion/sagab-insomnia.json). `bd.sql` es una instantánea: toda evolución sigue haciéndose con migraciones.
