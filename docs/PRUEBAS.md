# Pruebas y evidencia de SAGAB 3

## Campus, accesos y permisos

La entrada está en `/#/login`. Tras autenticarse, estudiantes y representantes abren `/#/parent`, DECE abre `/#/deceSeguimiento` y los demás roles abren `/#/dashboard`. El estudiante puede guardar enlaces a sus materias, tareas, calificaciones o calendario. Al recargar, SAGAB restaura la sesión antes de resolver el acceso al módulo.

| Vista | Laptop de 1366 × 768 | Teléfono de 390 × 844 |
| --- | --- | --- |
| Acceso | [Login de escritorio](capturas/aero/login-escritorio.png) | [Login móvil](capturas/aero/login-movil.png) |
| Escritorio estudiantil | [Panel de escritorio](capturas/aero/panel-escritorio.png) | [Panel móvil](capturas/aero/panel-movil.png) |

Las capturas provienen de Chromium con una cuenta sintética, el frontend compilado, la API Spring Boot y PostgreSQL. El nombre, el curso y la próxima tarea que aparecen en el panel proceden de esa base de pruebas.

**Recursos visuales.** La cuenta de Higgsfield rechazó la generación porque requiere el plan Basic o superior. ImageGen generó el campus y cuatro objetos académicos originales. El encuadre vertical deriva del mismo paisaje. Los cuatro iconos conservan su transparencia en WebP. El birrete es el logo existente de SAGAB y las acciones pequeñas usan Lucide. [Archivos del campus](../frontend/public/aero)

**Regresión de navegador.** En una instancia local con el fixture sintético de SAGAB, `npm run test:aero-browser` desde `frontend/` usa Chromium y la API real. Lee la contraseña del fixture desde `SAGAB_TEST_PASSWORD`, el ID del segundo estudiante desde `SAGAB_TEST_OTHER_STUDENT_ID` y el origen local desde `SAGAB_REVIEW_URL`. Se pueden exportar las capturas indicando un directorio en `SAGAB_CAPTURAS`.

El recorrido comprueba los cuatro enlaces académicos, la recarga, el acceso directo a administración, el cierre de sesión y el botón Atrás. También consulta notas, papeletas y entregas con el ID de otro estudiante y exige una respuesta 403. Con cuentas sintéticas `ci_dece` y `ci_auditor` se pueden incluir los siete roles mediante `SAGAB_TEST_EXTENDED_ROLES=1`. La prueba opcional `SAGAB_TEST_EXPIRY=1` espera el vencimiento de un JWT real en una instancia configurada para emitir tokens de un minuto.


El 25 de noviembre de 2026 pasaron los siete recorridos de rol, la revocación y el vencimiento real del JWT. También se comprobó el estado vacío con un segundo alumno y la navegación móvil con movimiento reducido. Maven ejecutó 180 pruebas con éxito y omitió dos integraciones opcionales que requieren la base local específica. El frontend pasó TypeScript, ESLint, 23 pruebas y la compilación de Vite.

## Matrículas y evaluaciones · 25 de noviembre de 2026

| Comprobación | Resultado |
| --- | --- |
| Java 17 y WAR ejecutable | Maven ejecutó 180 pruebas con éxito. Dos pruebas opcionales del repositorio histórico de usuarios requieren datos específicos y quedaron omitidas. |
| API y PostgreSQL | La aceptación HTTP pasó en bases aisladas PostgreSQL 17.10 y 18.6 con datos sintéticos. Se verificaron alta, consulta, actualización y retiro, el rechazo de roles ajenos, la revocación del enlace de activación y el retiro repetido. |
| Consultas paginadas | Se comprobaron filtros de matrícula, parámetros inválidos, páginas vacías y resultados por estado del intento. El promedio global se conservó al filtrar hasta obtener cero filas. |
| React y Nginx | Pasaron TypeScript, ESLint, los 18 contratos administrativos, las 5 pruebas del Worker y la compilación Vite. Compose validó la configuración local. |
| Plantillas de papel | Chromium abrió la plantilla en blanco y una evaluación guardada desde el frontend compilado y servido por Nginx. Se comprobó una hoja A4 con la pregunta y su imagen privada, sin mostrar la clave de respuestas. |
| Dependencias del frontend | `npm audit` reportó cero vulnerabilidades. |

## Verificación anterior

Fecha: 5 de noviembre de 2026. Rama: `feat/sagab-3-arquitectura-automatizacion`. Instalación de aceptación independiente: proyecto Docker `sagab3-review`; cuentas, alumnos, documentos y referencias exclusivamente sintéticos. No se modificó producción ni se borraron volúmenes o datos del usuario.

## Comprobaciones ejecutadas

| Comprobación | Resultado observado |
| --- | --- |
| `cd backend && mvn clean test` | 181 casos, cero fallos; 179 ejecutados y 2 opt-in omitidos. Incluye regresiones, arquitectura, correctores, autorización, OCR y trabajos financieros. |
| `npm run type-check` | Correcto. |
| `npm run lint` | Correcto, sin advertencias. |
| `npm run test:super-admin` | 18 contratos correctos. |
| `npm run test:cloudflare` | 5 pruebas correctas de proxy, cabeceras, multipart, redirecciones, fallos API y SPA. |
| `npm run build` | Bundle productivo generado con referencias de assets comprobadas. |
| `npm audit` | 0 vulnerabilidades reportadas. Baseline: 17. |
| Docker build backend/frontend | Compilación y ejecución real con Temurin Java 17.0.20; imágenes no publicadas. |
| Logs | Formato JSON ECS ejecutado y validado en una segunda instancia Java 17 aislada, sin publicar puertos. |
| Health interno | Backend/DB/Nginx saludables; readiness comprueba DB y almacenamiento. |
| Flyway | V43–V47 aplicadas realmente; validación de historial correcta. V37–V42 y legado conservados. |
| `sha256sum --check database/legacy-manifest.sha256` | Correcto. |
| Compose local y producción | `config --quiet` correcto; producción validada con marcadores, sin arrancar servicios institucionales. |
| Wrangler 4.158.0 `deploy --dry-run` | Correcto: Worker y binding ASSETS empaquetados, sin publicar. |
| Respaldo/restauración PostgreSQL | `pg_dump -Fc` y `pg_restore --exit-on-error` a una base nueva sintética; coinciden Flyway, cuentas, evaluaciones, pagos y total aprobado. |

Las dos pruebas opt-in omitidas son las históricas de `UsuarioRepositoryPostgresIntegrationTest`, que esperan una instalación/fixture particular y conexión localhost:5432. **NO VERIFICADO ese fixture heredado**; no se abrió el puerto DB ni se fabricaron datos nominales para activarlo. La aceptación descrita abajo sí utiliza PostgreSQL real y API completa.

## Aceptación HTTP con PostgreSQL

El script `scripts/verify-sagab3.py` verifica antes de preparar datos que el contenedor pertenezca al proyecto sintético y no haya cuentas activas ajenas a `ci_`. Genera contraseña/hash y tokens efímeros fuera de Git, en archivos `/tmp` con modo 0600. Cada ejecución financiera utiliza un rubro nuevo para poder repetir las pruebas sin eliminar historiales.

Recorridos comprobados:

- Docente publica → alumno guarda/recupera → entrega concurrente repetida → corrección objetiva → entrega canónica y libro automático; sin respuestas correctas antes del cierre.
- Un alumno ajeno y un representante de otro estudiante reciben 403. El endpoint tradicional de revisión no permite modificar una evaluación.
- Preguntas abiertas mantienen la nota oficial vacía hasta revisión. Múltiples intentos esperan todas las revisiones y consolidan el mejor.
- Publicación manual oculta puntos/nota hasta autorización; el servidor rechaza respuestas tardías y conserva lo aceptado dentro del plazo.
- Política y beca → generación mensual repetida sin cargos dobles → abono manual con clave repetida → comprobante privado EN_REVISION → OCR NO_CONFIGURADO, sin reducir saldo.
- CSV repetido sin movimientos dobles; un movimiento sin validación no puede conciliarse. La conciliación repetida/concurrente devuelve el mismo pago y actualizar saldo una sola vez.
- Agenda virtual por curso, exclusión de alumnos ajenos, integración de calendario y cancelación idempotente. El proveedor deshabilitado devuelve un mensaje explícito.

También pasaron los recorridos de tendencias y recuperación de trabajos financieros, con autorización y estado persistido. El resultado final de la última ejecución se conserva localmente en `/tmp/sagab3-e2e-final.log`; no contiene tokens ni respuestas de examen.

## Aceptación de interfaz en Chromium

`frontend/scripts/sagab3-browser.test.mjs` usa CDP y WebSocket de Node, sin agregar dependencias al producto. Se ejecuta contra React/Nginx y la API real, con los tokens sintéticos preparados por el script HTTP.

Se comprobó constructor con guardado automático, vista previa, foco contenido en modal, Escape, publicación, navegación por rol y pantalla de alumno de 390 px sin desborde horizontal. Se simuló pérdida real de conectividad, se cambió una respuesta, se recuperó conexión, se verificó su guardado y se recargó la página: la respuesta y el vencimiento persistido se conservaron. La entrega mostró nota oficial 10. Secretaría no recibió navegación de autoría de evaluaciones; el panel financiero cargó las tendencias reales y el estado de trabajos sin errores visibles. No hubo excepciones JavaScript no controladas.

La prueba detectó y ayudó a corregir rutas de HashRouter, autorización CORS del entorno de ensayo y momentos de carga de los controles. No sustituye una auditoría WCAG completa ni una prueba de carga o de todos los navegadores.

## Reproducir en instalación sintética

Requisitos: Docker/Compose, Python 3, `htpasswd`, Node y Chromium. Los scripts deben ejecutarse desde una sesión con acceso al socket Docker. No usar una institución real.

```bash
python3 scripts/start-sagab3-review.py
python3 scripts/verify-sagab3.py
cd frontend
npm run test:sagab3-browser
```

En este host, los puertos Docker publicados en loopback aceptan conexión pero agotan el tiempo de respuesta. El acceso entre contenedores funciona y readiness devuelve UP. No se cambió firewall ni configuración del escritorio. Para poder probar el navegador y API se utilizó un relay TCP loopback hacia **Nginx**, mediante Docker stdio:

```bash
# Terminal 1, desde la raíz. No publica PostgreSQL.
python3 scripts/review-http-relay.py
# Terminal 2, desde la raíz.
SAGAB_REVIEW_URL=http://127.0.0.1:18088 python3 scripts/verify-sagab3.py
cd frontend
SAGAB_REVIEW_URL=http://127.0.0.1:18088 npm run test:sagab3-browser
```

El relay admite exclusivamente el contenedor frontend del proyecto de aceptación. El origen 18088 solo está permitido en el entorno sintético. No es una instrucción de despliegue público. Las pruebas normales usan 8080/8088; la exposición remota sigue restringida a Nginx 8088 por túnel.

Comandos de calidad y preparación:

```bash
(cd backend && mvn clean test)
(cd frontend && npm run type-check && npm run lint && npm run test:super-admin && npm run test:cloudflare && npm run build && npm audit)
docker compose --env-file .env config --quiet
docker compose -f compose.production.yaml --env-file deploy/production/production.env.example config --quiet
sha256sum --check database/legacy-manifest.sha256
(cd frontend && WRANGLER_SEND_METRICS=false npx --yes wrangler@4.158.0 deploy --dry-run --outdir /tmp/sagab-worker)
```

Para detener el ensayo preservando datos: `docker compose -p sagab3-review --env-file /tmp/sagab3-review.env down`. No añadir `-v`. Los secretos efímeros de `/tmp` son necesarios para volver a conectar al volumen; si el sistema los limpia, no intentar reemplazarlos y perder acceso al estado conservado.

## Límites y pendientes externos

**NO VERIFICADO**: sesión real JaaS/audio/vídeo, OCR institucional HTTPS, SMTP, S3/R2, banco/pasarela real, DNS/Access/Tunnel administrado, HTTPS del dominio y publicación Cloudflare. Requieren cuenta, contrato, credenciales y permisos del operador. No se presenta el CSV sintético como integración bancaria real.

Pendientes funcionales explícitos: adaptadores Jitsi autohospedado/BigBlueButton, grabaciones y webhooks de asistencia efectiva, XLSX/pasarelas y ajustes retroactivos/reembolsos con política contable, comparación algebraica de fórmulas y multitenencia en una misma DB. No se simulan. Se mantienen deuda de acoplamiento entre módulos históricos y vistas extensas; SOLID está explicado con sus límites en [ARQUITECTURA.md](ARQUITECTURA.md).

El ensayo de restauración cubre PostgreSQL sintético. Restauración comercial completa con bucket privado, retención, monitoreo y recuperación de secretos sigue **NO VERIFICADA** hasta configurar esos servicios. La preparación local y el dry-run no equivalen a una publicación ni a una certificación de producción.
