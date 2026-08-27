# AGENTS.md — reglas de trabajo para SAGAB

## Alcance y arquitectura

SAGAB es una SPA React 18/Vite servida por Nginx, una API Java 17/Spring Boot 3.5 y PostgreSQL 17. La separación es `frontend/src` → HTTP `/api` → `backend` (controller, service, repository, model) → esquema `sagab`; la bitácora vive en `auditoria`. Docker Compose publica solamente Nginx en `127.0.0.1:8088` y la API en `127.0.0.1:8080`. PostgreSQL no se publica.

## Antes de cambiar código

- Lea `docs/manual-tecnico.md`, `docs/referencia-codigo.md` y el módulo completo afectado.
- Ejecute `git status`, preserve cambios ajenos y no reescriba migraciones ya aplicadas. Toda evolución de datos debe ser una migración aditiva nueva.
- No cambie reglas académicas, pesos, estados, roles ni formatos de documento sin validar su efecto en frontend, backend y SQL.
- No introduzca credenciales, datos personales, JWT, archivos `.env` ni muestras nominales reales al repositorio.

## Backend

- Los controllers validan DTO/parámetros y declaran `@PreAuthorize`; los services aplican además propiedad del recurso. Nunca confíe solo en ocultar una opción del frontend.
- Para cualquier ID de estudiante, entrega, asignación, pago o archivo compruebe pertenencia/autorización antes de devolver datos.
- Mantenga transacciones en services. Use locks pesimistas en cambios concurrentes sensibles (cuentas, entregas y solicitudes de nota).
- No concatene SQL. Use repositorios parametrizados. Evite N+1 con consultas por lote o `@EntityGraph`.
- Los errores al cliente deben ser genéricos cuando revelen existencia o estado de una cuenta; no registre contraseñas, tokens ni cuerpos sensibles.
- Los uploads se validan por firma/contenido y se descargan como `attachment`, `application/octet-stream`, `nosniff` y CSP sandbox.

## Frontend

- Use la capa `src/api`; no duplique `fetch` ni el manejo de JWT. Mantenga estados de carga, vacío y error visibles.
- Respete `RolSistema`, `NAV_POR_ROL` y rutas protegidas. La seguridad real sigue estando en backend.
- Evite HTML sin sanitizar y enlaces sin `noopener,noreferrer`. Mantenga etiquetas, foco, contraste y comportamiento responsive.
- No agregue una dependencia si la plataforma o una utilidad existente resuelve el caso. Compruebe su uso y auditoría antes de incorporarla.

## Base de datos y privacidad

- Los scripts estructurales se ejecutan en el orden explícito de `deploy/docker/init-db.sh`; el número del archivo no es por sí solo el orden de dependencia.
- No use `DROP`, truncados ni cascadas destructivas sin migración, respaldo, análisis de datos y procedimiento de rollback.
- Mantenga constraints, índices y entidades JPA sincronizados. Recuerde que `ddl-auto=validate` nunca migra el esquema.
- Redacte cédula, contraseñas y datos innecesarios en auditoría. Trate información médica, financiera y de menores como datos sensibles.

## Pruebas obligatorias

Antes de entregar un cambio ejecute, según alcance:

```bash
cd backend && mvn clean test
cd frontend && npm run type-check && npm run lint && npm run test:super-admin && npm run build
npm audit
docker compose --env-file .env config --quiet
```

Agregue regresiones para autorización, validación, carreras, cálculos o migraciones modificadas. No elimine ni relaje una prueba para conseguir verde. Marque como `NO VERIFICADO` cualquier integración que no se haya podido ejecutar.

## Documentación y despliegue

- Actualice los documentos correspondientes cuando cambien comandos, variables, puertos, roles, endpoints, migraciones o flujos.
- `.env.example` solo contiene marcadores; `.env` está ignorado. Los secretos de DB y JWT son obligatorios al arrancar.
- Para pruebas remotas exponga únicamente `http://localhost:8088` mediante Cloudflare Tunnel. Nunca exponga PostgreSQL ni el puerto 8080 directamente.
- Antes de producción exija HTTPS, secretos nuevos, respaldo/restauración probados, monitoreo, política de retención y un túnel administrado con Access; un Quick Tunnel es solo desarrollo.
