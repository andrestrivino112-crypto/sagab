# Despliegue mediante Cloudflare

React se publica mediante **Workers con Static Assets** y un proxy `/api` de destino fijo. Spring Boot sigue ejecutándose en JVM/Docker; PostgreSQL mantiene su volumen y red privada. No se ejecuta el JAR en Workers. Consulte el [binding oficial de Static Assets](https://developers.cloudflare.com/workers/static-assets/binding/).

```mermaid
flowchart LR
 B[Navegador HTTPS] --> W[Worker + Static Assets]
 W -->|/api y Access service token| A[Access · origen HTTPS]
 A --> T[Tunnel administrado]
 T --> N[Nginx · localhost 8088]
 N --> J[Spring Boot en servidor JVM]
 J --> P[(PostgreSQL privado persistente)]
 J --> F[Archivos privados S3/R2]
```

La alternativa integrada publica Nginx con la SPA y API por un único túnel, sin Worker. En ambas topologías el túnel apunta solamente a Nginx; nunca a PostgreSQL, 8080 ni gestión 9090.

## Compilar y validar sin publicar

```bash
cd frontend
npm ci
npm run type-check
npm run lint
npm run test:super-admin
npm run test:cloudflare
npm run build
npm audit
WRANGLER_SEND_METRICS=false npx --yes wrangler@4.158.0 deploy --dry-run --outdir /tmp/sagab-worker
```

Wrangler usa `dist`, binding `ASSETS`, fallback SPA y ejecución prioritaria del Worker en `/api`, `/api/*`, `/healthz`. Se conserva HashRouter: `/#/evaluaciones`, `/#/aulas-virtuales`. Una ruta de documento recibe la SPA; un error API conserva JSON y código HTTP, sin convertirse en `index.html`.

`SAGAB_API_ORIGIN` exige HTTPS sin ruta, query ni credenciales en URL. El marcador incluido devuelve 503 hasta configurar un origen real y los secretos Access. El proxy no toma destinos del navegador, no sigue redirecciones del origen, filtra cookies y cabeceras falsas y conserva Bearer/uploads. API usa `no-store`; solo assets con hash tienen caché larga. CSP y cabeceras están en `public/_headers`.

## Preparar Java, DB y archivos

Use servidor compatible con Docker/JVM, almacenamiento persistente, SMTP real y bucket privado para el Compose comercial. Complete `deploy/production/production.env.example` y archivos secretos externos a Git. Cada institución necesita instalación/base y secretos independientes; no existe multitenencia compartida.

```bash
# Desde la raíz; configure los valores y archivos antes.
docker build -t sagab-backend:revision ./backend
docker build -t sagab-frontend:revision ./frontend
docker compose -f compose.production.yaml --env-file /ruta/privada/production.env config --quiet
```

Producción exige referencias de imagen inmutables `SAGAB_BACKEND_IMAGE`, `SAGAB_FRONTEND_IMAGE`, disponibles en el registro autorizado antes de usar `pull_policy: always`. Siga [deploy/production/README.md](../deploy/production/README.md) para aprovisionar roles, aplicar Flyway, cerrar el migrador y completar onboarding antes de abrir tráfico. `ddl-auto=validate` no migra. No sustituya este flujo por scripts SQL aislados.

Readiness `/actuator/health/readiness` en 9090 interno comprueba DB y almacenamiento; liveness `/actuator/health/liveness`. `/healthz` del borde solo confirma que responde Nginx/Worker. El perfil `production` emite JSON ECS. No habilitar DEBUG ni registrar cuerpos, JWT o URLs de reunión.

## Tunnel, Access y dominio

Configure un túnel administrado para `origen-api.institucion.edu` hacia `http://localhost:8088` si cloudflared corre en el host, o `http://frontend:8080` en el perfil Compose. Cree una aplicación Access que proteja el origen y una política Service Auth para un token exclusivo del Worker. Ocultar el hostname no constituye protección.

En `wrangler.jsonc`, cambie el origen y configure un dominio de una zona administrada por la cuenta:

```jsonc
"vars": { "SAGAB_API_ORIGIN": "https://origen-api.institucion.edu" },
"routes": [{ "pattern": "sagab.institucion.edu", "custom_domain": true }]
```

CORS y public URL del backend deben usar el dominio público exacto, HTTPS y sin barra final. DB/JWT/OCR/JaaS permanecen exclusivamente en backend. Los secretos del Worker sirven para alcanzar el origen privado:

```bash
cd frontend
WRANGLER_SEND_METRICS=false npx --yes wrangler@4.158.0 secret put SAGAB_ACCESS_CLIENT_ID
WRANGLER_SEND_METRICS=false npx --yes wrangler@4.158.0 secret put SAGAB_ACCESS_CLIENT_SECRET
# Publicación: ejecutar por el operador autorizado tras revisar el dry-run.
WRANGLER_SEND_METRICS=false npx --yes wrangler@4.158.0 deploy
```

Estos comandos requieren cuenta/permisos; no se ejecutaron contra una cuenta real. Nunca incluir secretos en `VITE_*`, Wrangler, archivos públicos o bundle. `SAGAB_ALLOW_LOCAL_ORIGIN=true` es exclusivamente para pruebas locales. Un Quick Tunnel es solo desarrollo con datos sintéticos; producción requiere túnel administrado, Access, HTTPS y reglas WAF/rate limit. Revise límites de upload/timeout y coste del plan: el límite de Spring no elimina uno menor del borde.

## Verificar y operar

```bash
curl --fail https://sagab.institucion.edu/healthz
curl --include https://sagab.institucion.edu/api/auth/me
# Sin sesión: 401 JSON. El origen sin Access debe denegar acceso.
docker compose -f compose.production.yaml --env-file /ruta/privada/production.env logs --tail 100 backend frontend cloudflared
```

Compruebe TLS en ambos dominios, recarga interna, permisos, uploads y descargas. Evite copiar respuestas privadas/tokens a tickets. Cloudflare debe excluir cuerpos y queries sensibles de logs; `observability.enabled=false` por defecto.

Actualización: respaldo DB/archivos, restauración aislada comprobada, etiquetas nuevas, migraciones aditivas y health antes de abrir tráfico. No ejecutar `down -v`, `flyway clean` ni editar V43–V47 aplicadas. Una reversión de imagen necesita compatibilidad con el esquema; restaurar DB requiere coordinar escrituras para evitar pérdida de datos. Siga [el runbook PostgreSQL](runbook-base-datos-produccion.md) y scripts existentes de `deploy/production`, incluyendo bucket privado y secretos de recuperación.

**NO VERIFICADO:** DNS, Access, Tunnel administrado, publicación Worker, HTTPS del dominio, SMTP, OCR, S3/R2 y sesión JaaS en cuentas reales. Compilación, pruebas del proxy y dry-run tienen evidencia en [PRUEBAS.md](PRUEBAS.md).
