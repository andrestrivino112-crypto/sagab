# Auditoría completa de SAGAB

> **Informe histórico del 16 de agosto de 2026.** Conserva la evidencia y los hallazgos de esa
> revisión; no describe el estado final posterior. Para la ruta vigente consulte
> `deploy/production/README.md`, `docs/runbook-base-datos-produccion.md` y
> `docs/alcance-comercial-y-privacidad.md`. La aceptación actual llega a Flyway V42 e incluye un
> backup/restore aislado de base y storage.

**Fecha:** 16 de agosto de 2026  
**Alcance:** repositorio completo, estado de trabajo existente, frontend, backend, PostgreSQL, Docker, seguridad, pruebas y preparación de despliegue.  
**Criterio:** revisión estática, pruebas automatizadas antes/después, build de producción, migración limpia y smoke tests. Lo no ejecutado se identifica como **NO VERIFICADO**.

## Actualización verificada — 24 de agosto de 2026

Después del corte histórico de este informe se cerraron las deudas principales de identidad,
migraciones y operación: tokens de activación/recuperación aleatorios de un uso, Flyway V37–V42,
roles mínimos, auditoría con allowlist, integridad financiera concurrente, particiones, backup y
restore aislados, CI de PostgreSQL y contenedores endurecidos. ESLint 10 quedó integrado en
`package.json` y CI; `npm run lint` termina sin errores ni advertencias.

La verificación vigente es: 132 pruebas backend sin fallos (2 integraciones omitidas en el perfil
unitario), 16/16 contratos frontend, TypeScript, lint y build verdes, aceptación V37–V42 con
restauración de base y storage, `npm audit` con cero vulnerabilidades y Trivy sin hallazgos
HIGH/CRITICAL en las imágenes finales. Los límites externos para una publicación comercial real
están enumerados en `docs/alcance-comercial-y-privacidad.md` y `deploy/production/README.md`.

## Resumen ejecutivo

SAGAB tiene una arquitectura por capas comprensible y una cobertura unitaria útil, pero el estado inicial contenía tres riesgos altos: un docente era considerado propietario de cualquier estudiante (IDOR transversal), la generación de papeletas no comprobaba pertenencia y un archivo HTML subido podía renderizarse en el mismo origen y leer el JWT almacenado en `sessionStorage`. También había enumeración de usuarios en login, recuperación capaz de tomar otra cuenta `SUPER_ADMIN`, carreras al revisar tareas, dependencias vulnerables y secretos locales conocidos en Compose.

Las correcciones preservan la arquitectura y el negocio: autorización centralizada por estudiante/paralelo, descarga opaca y forzada, mensajes de autenticación uniformes, lock de entrega, roles ordenados, validaciones alineadas con PostgreSQL, consultas de asistencia/autores por lote, secretos obligatorios y puertos en loopback. Spring Boot pasó de 3.3.5 a 3.5.16; React Router se actualizó y se retiraron ExcelJS y la fuente empaquetada que no tenían uso. La auditoría npm final reportó 0 vulnerabilidades.

El repositorio ya tenía una cantidad considerable de cambios sin confirmar antes de esta auditoría. No se creó un commit de restauración porque habría mezclado trabajo ajeno; se preservó ese estado y no se revirtieron archivos del usuario.

## Estado inicial

- Rama `main`, con seguimiento de `origin/main`.
- 72 archivos rastreados ya modificados y varios archivos nuevos no rastreados antes de intervenir.
- Backend: Java 17, Spring Boot 3.3.5, Maven, 94 pruebas iniciales: 2 fallos, 2 omitidas.
- Frontend: React 18, Vite 6.4.3; typecheck y build pasaban; 4 vulnerabilidades npm de producción (moderadas).
- Base: PostgreSQL 17 en Compose, 36 scripts SQL totales y 30 estructurales en el inicializador.
- Docker: servicios existentes detenidos; frontend publicado en todas las interfaces (`8088:80`).
- Cloudflare: no había configuración ni binario `cloudflared` instalado.
- No existía `AGENTS.md`; README y manuales previos tenían versiones/conteos desactualizados.

Los dos fallos iniciales de `AuditoriaControllerValidationTest` no demostraban un fallo de producción: el test construía el controller sin el proxy de validación de Spring. Se corrigió el fixture para ejecutar `MethodValidationInterceptor` y mantener la aserción de respuesta 400.

## Arquitectura encontrada

```mermaid
flowchart LR
    U[Usuario por rol] --> N[Nginx / React SPA\n127.0.0.1:8088]
    N -->|/api| S[Spring Boot 3.5\n127.0.0.1:8080]
    S --> C[Controllers + DTO validation]
    C --> V[Services + autorización de propiedad]
    V --> R[Spring Data repositories]
    R --> P[(PostgreSQL 17\nesquema sagab)]
    P --> A[(auditoria\ntriggers JSONB)]
    V --> F[(Storage local o S3/R2)]
```

La SPA usa rutas protegidas y una capa API tipada. El backend autentica JWT HS256, reconstruye el usuario en base de datos y valida `auth_version`/estado en cada petición. Los controllers aplican RBAC y los services deben aplicar pertenencia. PostgreSQL es la fuente de verdad del esquema (`ddl-auto=validate`) y registra cambios mediante contexto transaccional.

## Hallazgos

| ID | Severidad | Problema | Archivo aproximado | Estado | Solución / verificación |
| -- | --------- | -------- | ------------------ | ------ | ----------------------- |
| SEG-01 | ALTO | XSS almacenado al servir HTML inline en el mismo origen; podía leer el JWT | `StorageController`, `StorageService` | Corregido | descarga binaria `attachment`, `nosniff`, CSP sandbox y override equivalente en S3; prueba `StorageControllerSecurityTest` |
| AUT-01 | ALTO | DOCENTE pasaba `esPropio` para cualquier estudiante, afectando notas, asistencia, tareas y recursos | `EstudianteService:112` | Corregido | comprueba el paralelo contra asignaciones reales; 2 pruebas nuevas |
| AUT-02 | ALTO | Papeleta por ID sin comprobar pertenencia | `CalificacionController/Service` | Corregido | se pasa `Authentication`, se exige `esPropio`; prueba negativa nueva |
| AUT-03 | ALTO | Un superadministrador podía restablecer la clave de otro y suplantarlo | `SuperAdminService:63` | Corregido | operación denegada y auditada; prueba de regresión |
| CON-01 | ALTO | Dos revisiones simultáneas podían sobrescribir nota/notificar dos veces | `TareaService:259` | Corregido | `findByIdForUpdate`; prueba de contrato del lock |
| DAT-01 | ALTO | Cambiar el parcial de una tarea con entregas dejaba calificaciones agregadas inconsistentes | `TareaService:120` | Corregido | se bloquea al existir entrega iniciada; prueba de regresión |
| DEP-01 | ALTO | Spring Boot 3.3.5 fuera de soporte OSS y alcanzado por avisos posteriores | `backend/pom.xml` | Corregido | actualizado a 3.5.16; clean build y 103 pruebas |
| DEP-02 | MEDIO | React Router, ExcelJS/uuid vulnerables | `frontend/package*.json` | Corregido | Router 7.18.2; ExcelJS retirado; `npm audit`: 0 |
| AUTH-01 | MEDIO | Login revelaba cuenta inactiva/bloqueada mediante 423 y texto distinto | `GlobalExceptionHandler` | Corregido | toda `LockedException` devuelve 401 genérico; prueba nueva |
| AUTH-02 | MEDIO | Orden arbitrario de roles podía cambiar el rol principal del frontend | `AuthService` | Corregido | prioridad estable SUPER_ADMIN→…→ESTUDIANTE; prueba nueva |
| PERF-01 | MEDIO | Consulta de ausencias consecutivas por cada marca | `AsistenciaService` | Corregido | consulta por paralelo y mapa; prueba verifica que no se llama la consulta individual |
| PERF-02 | MEDIO | Autor de cada recurso se consultaba fila por fila y asociaciones podían ser lazy | `RecursoAcademicoService/Repository` | Corregido | `findAllById` por lote + `@EntityGraph` |
| CFG-01 | MEDIO | Compose incluía secretos conocidos y frontend escuchaba en toda la LAN | `compose.yaml`, `application.yml` | Corregido | secretos obligatorios por `.env`; rotación del rol DB; ambos puertos en loopback |
| CFG-02 | MEDIO | Nginx sin CSP ni cabeceras suficientes | `frontend/nginx.conf` | Corregido | CSP, DENY, nosniff, referrer y permissions policy |
| CFG-03 | ALTO | La primera imagen endurecida de Nginx entraba en un ciclo de reescritura y devolvía 500 porque faltaba `root` | `frontend/nginx.conf` | Corregido en segunda auditoría | se restauraron `root` e `index`; smoke real final: `/` 200, `/api/auth/me` 401 |
| AUTH-03 | BAJO | Spring creaba y mostraba en logs una contraseña Basic aleatoria no utilizada | `SagabApplication` | Corregido en segunda auditoría | exclusión explícita de `UserDetailsServiceAutoConfiguration`; el log final no contiene credencial generada |
| DB-01 | MEDIO | `setup_db.sh` podía continuar después de un error SQL de `psql` | `database/setup_db.sh` | Corregido | `-X -v ON_ERROR_STOP=1`; scripts pasan `bash -n` |
| VAL-01 | MEDIO | Colecciones/strings/importes sin límites coherentes con BD | DTO/controllers | Corregido | límites de asistencia, mensajes, matrícula, finanzas, búsqueda y solicitudes |
| DEAD-01 | BAJO | ExcelJS y `@fontsource/inter` no tenían ninguna referencia | `frontend/package.json` | Eliminado | 99 paquetes retirados inicialmente; build verde |
| DEAD-02 | BAJO | UI histórica de ingreso manual sigue compilada aunque el modo sea inaccesible y sus endpoints estén `denyAll` | `GradesView.tsx`, `sagab.ts` | Pendiente | retirarla en una rama focalizada, junto con contrato API, tras validar que no se reactivará |
| PRIV-01 | MEDIO | Reset inicial usa cédula como clave temporal (PII predecible) | `SuperAdminService` y flujos de alta | Pendiente | migrar a invitaciones de un uso/canal seguro; hoy se fuerza cambio y nunca se devuelve la clave |
| PRIV-02 | MEDIO | Auditoría puede conservar PII operativa/médica más allá de cédula y hash | funciones `auditoria.fn_auditar` | Pendiente | definir retención/minimización institucional antes de borrar datos históricos |
| OPS-01 | MEDIO | No existe rate limit distribuido ni observabilidad/healthcheck de aplicación | seguridad/despliegue | Pendiente | aplicar Cloudflare Access/WAF o gateway y métricas/health autorizadas |
| OPS-02 | MEDIO | Migraciones son scripts ordenados, sin tabla formal de versión Flyway/Liquibase | `database/`, init scripts | Pendiente | adoptar versionado formal sin reescribir el historial existente |

## Problemas críticos

No se confirmó una vulnerabilidad de severidad **CRÍTICA** (ejecución remota, exposición pública de PostgreSQL o secreto operativo vigente). SEG-01 y AUT-01 eran de severidad alta y debían resolverse antes de exponer la aplicación.

## Problemas altos

Se confirmaron ocho hallazgos altos: XSS almacenado, dos fronteras IDOR, recuperación insegura entre superadministradores, carrera al revisar tareas, inconsistencia al cambiar el parcial, framework backend fuera de soporte y la regresión Nginx descubierta al reconstruir. Todos están corregidos y verificados en la tabla.

## Problemas medios

Los hallazgos medios abarcaron dependencias, enumeración de cuentas, rol principal no determinista, consultas N+1, secretos/puertos, cabeceras, scripts y validaciones. Los pendientes medios son las claves iniciales basadas en cédula, retención de PII, rate limit/observabilidad y versionado formal de migraciones.

## Problemas bajos

Se retiraron dos dependencias muertas y se desactivó la autoconfiguración Basic innecesaria. Sigue pendiente retirar la UI histórica inaccesible de ingreso manual de notas, después de decidir formalmente que ese flujo no volverá.

## Vulnerabilidades

Las vulnerabilidades confirmadas fueron XSS almacenado/token theft potencial, IDOR académico, toma de cuenta entre superadministradores, enumeración de estado de cuenta, secretos de desarrollo reutilizables y paquetes npm vulnerables. No se encontró inyección SQL ni exposición directa de PostgreSQL. El escaneo SAST/container dedicado es **NO VERIFICADO** porque sus herramientas no están instaladas.

## Bugs

Los bugs funcionales principales fueron la carrera en revisión de entregas, el cambio de parcial con calificaciones ya derivadas, el rol principal dependiente del orden de un `Set`, validaciones desalineadas y consultas repetitivas. La segunda auditoría encontró además el ciclo de reescritura Nginx. Todos esos bugs están corregidos.

## Vulnerabilidades y bugs corregidos

### Descargas y uploads

La validación por firma ya era mejor que confiar en extensión, pero aceptar texto/HTML y devolver el MIME original permitía ejecutar contenido activo. La corrección mantiene los formatos funcionales y cambia la semántica de entrega: nunca se renderiza un upload como documento del origen SAGAB. Para S3 se firman overrides de `Content-Disposition` y `Content-Type`.

### Autorización de datos académicos

`esPropio` es el punto compartido por varios módulos. El atajo DOCENTE=true convertía un solo bug en un IDOR transversal. Ahora ADMIN/SUPER_ADMIN mantienen acceso global; un docente solo accede si dicta alguna asignación en el paralelo del estudiante; estudiante y representante conservan sus relaciones 1:1/1:N.

### Consistencia y concurrencia

La revisión de entregas se serializa con un lock de fila. El cambio de parcial se prohíbe cuando hay trabajo iniciado para no dejar un promedio automático en el parcial anterior. La asistencia calcula alertas después del guardado con un único agregado por paralelo.

### Configuración

Compose ya no tiene secretos utilizables por defecto. La base recibe `SAGAB_DB_APP_PASSWORD` y el inicializador rota el rol `sagab_app` después de crear el esquema. Spring exige DB/JWT en entorno. `.env.example` explica cómo generarlos y `.env` permanece ignorado.

## Código muerto eliminado

- Dependencia `exceljs`: no existían imports ni exportaciones que la usaran.
- Dependencia `@fontsource/inter`: la interfaz usa el stack CSS local/sistema y no había import.

No se eliminaron tablas `refresh_token`, permisos ni estructuras de incidencias: aunque su uso actual sea parcial, son contratos persistidos y una eliminación sería destructiva. Tampoco se borró la pantalla histórica inaccesible de notas en esta intervención por estar mezclada con cambios funcionales del usuario; queda registrada como deuda.

## Código duplicado y arquitectura

La duplicación principal está en comprobaciones `ROLE_ADMIN || ROLE_SUPER_ADMIN` y en estados de carga de vistas. No justifica por sí sola una reescritura. La arquitectura Controller→Service→Repository es consistente; la recomendación es introducir helpers de autoridad solo cuando un cambio funcional toque esas zonas. La autorización de propiedad sí se centralizó porque tenía impacto real de seguridad.

## Problemas de rendimiento

Se eliminaron dos patrones N+1: conteo de ausencias por cada estudiante y resolución de autores por recurso. Permanecen chunks frontend grandes, aunque ya están diferidos, y falta medir consultas/latencia con datos de volumen representativo.

## Problemas de base de datos

- Se revisaron PK, FK, constraints, índices parciales/compuestos, enums, triggers y correspondencia JPA de las entidades en uso.
- Las migraciones 33–36 agregan solicitudes de cambio de nota, calendario de notificaciones, matrícula sin cuenta familiar y eliminación segura.
- El orden real tiene una excepción histórica (09 antes de 07); ambos inicializadores lo declaran de forma explícita.
- No se ejecutó ningún `DROP`, reset o borrado de volumen del usuario.
- La instalación limpia usa un proyecto/volumen Docker separado, con `ON_ERROR_STOP`.

Riesgos pendientes de datos: no hay una tabla de versión de migraciones; almacenamiento externo y transacción DB no forman una transacción distribuida, por lo que una caída excepcional puede dejar un objeto huérfano; la auditoría necesita política formal de retención.

## Problemas de frontend

Puntos positivos: TypeScript estricto, API central, rutas diferidas, estados de carga/error/vacío, componentes reutilizables, portal por roles y enlaces externos seguros. Se comprobó compatibilidad con React Router 7.18.2. Los chunks pesados restantes son `DashboardView` (~465 kB sin gzip) y jsPDF (~391 kB); están diferidos, pero conviene dividir el dashboard/gráficos y cargar PDF solo al generar.

En el corte histórico aún no existía script `lint`. Desde la actualización del 24 de agosto,
ESLint 10 y React Hooks se ejecutan con `--max-warnings=0`; typecheck, lint y build están verificados.

## Problemas de backend

Puntos positivos: JWT se valida contra usuario/estado/`auth_version`; BCrypt; transacciones; `ddl-auto=validate`; errores centralizados; consultas parametrizadas; DTO; RBAC en controllers; auditoría contextual. Las pruebas nuevas cubren los límites de seguridad introducidos. Quedan por agregar pruebas de integración PostgreSQL automáticas en CI y rate limiting externo.

## Cambios realizados

- Actualización de framework/dependencias y lockfile.
- Correcciones de autorización, concurrencia, XSS, enumeración, determinismo de roles y validación.
- Reducción de consultas N+1.
- Endurecimiento de Nginx, Compose, secretos y scripts SQL.
- Pruebas de regresión nuevas/ampliadas.
- Documentación completa, reglas para agentes y artefacto PDF.

## Archivos modificados

Los cambios se concentran en `backend/pom.xml`; controllers de calificaciones/storage/solicitudes; services `AsignacionDocenteService`, `AsistenciaService`, `AuthService`, `CalificacionService`, `EstudianteService`, `RecursoAcademicoService`, `StorageService`, `SuperAdminService`, `TareaService`; DTO de asistencia/finanzas/matrícula/mensajes; repositorios de asignaciones/recursos; handler global; pruebas asociadas; `compose.yaml`, scripts de inicialización, `application.yml`, `frontend/nginx.conf`, `frontend/package*.json`, `.env.example`, `AGENTS.md` y `docs/`.

Había muchos otros archivos modificados por el usuario antes de comenzar; este informe no se atribuye esos cambios. No se eliminó ningún archivo del repositorio.

## Archivos eliminados

Ninguno. Solo se retiraron dependencias declaradas y sus entradas mecánicas del lockfile.

## Tests ejecutados y actualización final

| Comando | Inicial | Final |
| --- | --- | --- |
| `mvn test` / `mvn clean test` | 94; 2 fallos de fixture, 2 omitidas | 132; 0 fallos, 2 omitidas PostgreSQL |
| `npm run type-check` | OK | OK |
| `npm run test:super-admin` | 10/10 | 16/16 |
| `npm run build` | OK | OK con Router 7 |
| `npm audit --omit=dev` | 4 moderadas | reemplazado por auditoría total final |
| `npm audit` | no era 0 | 0 vulnerabilidades |
| `bash -n …` | OK | OK |
| `docker compose … config --quiet` | OK | OK con secretos obligatorios |
| instalación Docker limpia + smoke HTTP | no ejecutada | PostgreSQL 17.10 saludable; frontend 200; ruta protegida y login inválido 401 |
| `npm run lint` | **NO VERIFICADO** | OK, ESLint/React Hooks sin advertencias |
| aceptación PostgreSQL/Flyway/restore | **NO VERIFICADO** | OK hasta V42, incluida restauración DB + storage |
| escáner de contenedores | **NO VERIFICADO** | Trivy: 0 HIGH/CRITICAL en backend y frontend |

Las 2 pruebas omitidas requieren PostgreSQL mediante variables de integración. La inicialización Docker limpia y los smoke tests cubren la conexión real, aunque se recomienda ejecutarlas explícitamente en CI.

## Resultados

La matriz automatizada actual está verde: 134 pruebas backend sin fallos (2 integraciones PostgreSQL omitidas por configuración), 16/16 contratos frontend, typecheck, lint y build exitosos, auditoría npm sin vulnerabilidades, aceptación PostgreSQL/Flyway con backup/restore, imágenes Trivy sin HIGH/CRITICAL, scripts/Compose válidos y smoke Docker real correcto.

## Problemas restantes

1. Provisionar la identidad real del primer administrador mediante bootstrap de un uso; actualmente no hay una cuenta activa conocida.
2. Configurar dominio, túnel administrado/Access, SMTP, storage privado, secretos del cliente y monitoreo en la infraestructura real.
3. Ensayar PITR, RPO/RTO y restauración completa en el proveedor/bucket definitivos, no solo en el entorno aislado.
4. Aprobar institucionalmente retención, privacidad de menores, términos/licencia y canal de incidentes.
5. Retirar la UI/API histórica de notas manuales tras confirmar que el flujo no volverá y resolver huérfanos storage/DB con outbox o reconciliación.
6. Medir carga real, dividir chunks grandes y agregar Playwright/axe y SAST de código en CI.

## Recomendaciones futuras

Complete la puerta comercial de `deploy/production/README.md` con los datos y proveedores reales de la institución. Mantenga cada cliente en un stack/base/bucket independiente, no abra PostgreSQL ni el backend directamente a Internet y conserve la retirada del flujo histórico de notas como cambio focalizado posterior.

## Segunda auditoría

Se volvió a revisar el diff de seguridad y se reconstruyó desde cero. Esa prueba encontró dos regresiones de configuración que una revisión exclusivamente estática no habría revelado: un 500 en la SPA por falta de `root` en Nginx y la autoconfiguración Basic no utilizada de Spring. Ambas se corrigieron, se reconstruyeron las imágenes y el smoke final confirmó frontend 200, rutas privadas 401, mensaje de login genérico, PostgreSQL 17.10 saludable y cabeceras CSP/anti-framing reales. Las correcciones no abren PostgreSQL, no relajan autenticación y no exponen el MIME de uploads. Los tests verifican controles positivos/negativos y el build usa Java 17 dentro de Docker. No se afirma preparación de producción total: faltan gobierno de secretos/cuentas iniciales, observabilidad, rate limit, CI integrada y prueba formal de backup/restore.

## Estado final

**Estado final actualizado:** candidato técnico para una instalación dedicada por institución y apto para desarrollo local. La publicación comercial real permanece condicionada a identidad inicial, dominio/túnel administrado, servicios/secretos del cliente, monitoreo, pruebas operativas del proveedor y aprobación institucional de privacidad/contrato.
