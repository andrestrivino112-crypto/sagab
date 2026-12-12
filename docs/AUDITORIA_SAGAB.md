# Auditoría de evolución SAGAB 3.0

Fecha: 4 de noviembre de 2026. Rama de trabajo: `feat/sagab-3-arquitectura-automatizacion`.
Referencia inicial: `9cc0c65`. Este documento describe la inspección previa a la implementación;
los resultados ejecutados se consolidan en `PRUEBAS.md`.

## Inventario y preservación

Se inspeccionaron los árboles de frontend, backend, SQL, despliegue, documentación, pruebas y CI,
el manual técnico, la referencia de código y los módulos afectados completos. Se preservan los
archivos inicialmente ajenos a Git: `.idea/`, `compose.demo.yaml` y los documentos/generadores
comerciales de planes y propuesta económica. No se cambian migraciones V37–V42 ni el legado
congelado por `database/legacy-manifest.sha256`. Las pruebas de ejecución usarán una instalación
aislada, sin reutilizar datos ni volúmenes existentes.

## Arquitectura encontrada

React 18/TypeScript/Vite → Nginx `/api` → Spring Boot 3.5/Java 17 → JPA/PostgreSQL 17.
Un único backend con paquetes técnicos globales: 21 controllers, 32 servicios, 28 repositorios,
28 entidades y 18 contenedores DTO. No se detectaron ciclos en el grafo de imports de clases del
backend. Los controllers inspeccionados no importan repositorios. Hay acoplamiento transversal
entre servicios y repositorios de dominios distintos; las fronteras funcionales no se comprueban
automáticamente. La solución es un monolito por capas con módulos lógicos, aún no encapsulados.

Frontend concentra contratos de dominio en `api/sagab.ts`; `api/client.ts` centraliza transporte,
JWT y errores. Las vistas más extensas son ParentPortal (1259 líneas), GradesView (801),
TareasView (705) y MisMateriasView (656). Son candidatas a extracción gradual por funcionalidad,
conservando rutas, estilos, roles y estados de carga/error/vacío.

## Funciones existentes y reutilizables

- Matrícula, cuentas, asignaciones, tareas/entregas, libro automático, solicitudes de cambio de
  nota, asistencia, recursos, calendario, mensajes, notificaciones, DECE, finanzas y auditoría.
- `EntregaTarea` revisada es la fuente canónica de notas por actividad; el servicio sincroniza
  el promedio en `Calificacion` para informes. La columna promedio conserva el esquema
  histórico generado 20/20/60. El ingreso manual de calificaciones está deshabilitado.
- Finanzas ya admite abonos parciales; unique estudiante/rubro/mes evita obligaciones duplicadas.
  V38 serializa el saldo de una obligación e impide sobrepagos y comprobantes repetidos.
- Calendario y materiales existentes permiten integrar sesiones sin duplicar el catálogo académico.
- Compose de desarrollo y producción, Flyway separado con baseline validado 36, volúmenes,
  copias/restauración, healthchecks internos y despliegue con Tunnel administrado ya existen.

## Seguridad y permisos

Se conservan SUPER_ADMIN, ADMIN, AUDITOR, DECE, DOCENTE, REPRESENTANTE y ESTUDIANTE.
JWT mínimo HS256 con expiración, emisor/audiencia y revocación por auth_version; roles vigentes
se consultan en la BD. BCrypt 12, activación/recuperación opaca de un uso, respuestas públicas
uniformes, límites de login y doble autorización por rol y recurso. Los archivos tienen validación
por contenido, almacenamiento privado y descarga firmada. El JWT vive en sessionStorage: sigue
siendo necesario prevenir XSS. Los nuevos endpoints deberán conservar estas barreras.

El aislamiento comercial actual es **una instalación y base independientes por institución**.
No hay tenant_id general ni soporte aprobado para instituciones compartiendo una base. No se
presentará esa modalidad como multitenencia segura; dominio, secretos, DB y almacenamiento
deben permanecer independientes.

## Hallazgos que requieren corrección

| Prioridad | Hallazgo | Consecuencia / tratamiento |
|---|---|---|
| P0 | Sin límites funcionales comprobados | Introducir contratos públicos y pruebas de arquitectura; migrar progresivamente. |
| P0 | Promedios sincronizados sin lock común de alumno | Revisiones simultáneas de actividades distintas pueden persistir un promedio desactualizado. Serializar antes de agregar. |
| P0 | Aprobación/rechazo financiero sin lock de pago | Decisiones opuestas concurrentes pueden sobrescribirse; establecer transiciones idempotentes. |
| P0 | DTO/UI y mora usan valor nominal tras abonos | Mostrar/calcular saldo real y total aprobado; conservar compatibilidad. |
| P0 | Validación financiera incompleta | Rechazar montos/textos inválidos y transferencias manuales incompatibles con constraints. |
| P1 | Sin evaluaciones interactivas | Integrar intentos/respuestas con Tarea/EntregaTarea, sin duplicar libro ni exponer soluciones. |
| P1 | Rutas de tareas podrían modificar evaluaciones vinculadas | Proteger dichas tareas mediante contrato público de evaluación. |
| P2 | Pago manual sin clave de idempotencia | Reintentos pueden crear abonos dobles; añadir clave y verificar payload. |
| P2 | Upload y DB no comparten transacción | Compensar objetos de comprobantes ante rollback. |
| P2 | Sin generación mensual ni conciliación bancaria | Añadir configuración autorizada, claves únicas y conciliación de fuente confiable. CSV/OCR nunca acreditan recepción por sí solos. |
| P3 | Sin aulas/horario recurrente ni proveedor | Añadir sesiones autorizadas y proveedor configurable; reunión externa no se considera probada sin credenciales. |
| P3 | CSP y Permissions-Policy niegan frames/cámara/micrófono | La videollamada requiere política precisa o apertura externa segura. |
| P4 | Vistas y contratos globales extensos | Extraer nuevas funciones a features; conservar identidad y navegación. |
| P5 | Sin frontend preparado para Static Assets/Workers | Incorporar proxy mismo origen, SPA, headers y configuración sin secretos Vite. |

## Línea base y alcance de verificación

Antes de modificar código se lanzaron `mvn clean test`, type-check, lint, contratos SUPER_ADMIN,
build frontend y npm audit. `docker compose --env-file .env config --quiet` pasó y Docker está
disponible (29.7.2). Java del host es 26; el proyecto compila con release 17. Se comprobará además
el runtime Java 17 de la imagen. Hay imágenes PostgreSQL 17 y Flyway disponibles. Los resultados
finales y limitaciones se registrarán con evidencia, sin dar por probadas integraciones externas.

## Orden de ejecución aprobado por el encargo

1. Preservar estado y registrar auditoría; corregir concurrencia y establecer fronteras.
2. Evaluaciones con plazo del servidor, persistencia, corrección e integración canónica de notas.
3. Finanzas: saldo, transición segura, idempotencia, generación y conciliación autorizada.
4. Sesiones virtuales y calendario, con proveedor privado configurable y acceso por asignación.
5. Navegación e interfaz por rol, regresiones, ejecución local aislada y preparación Cloudflare.

Cada migración nueva será aditiva. No se modifican pesos, escala 1–10, roles ni estados históricos
sin comprobar sus contratos en SQL, backend y frontend. Cambios comerciales dependientes de
proveedor, SMTP, OCR, banco o videoconferencia se documentarán como NO VERIFICADO si no se
pueden ejecutar con una configuración real.


## Resultado de la evolución — 5 de noviembre de 2026

Se implementó la reorganización funcional del backend y las tres capas internas, con pruebas de arquitectura y fachadas para los módulos nuevos. Los controllers de auditoría delegan la persistencia. Evaluaciones utiliza la entrega oficial y el libro existentes; finanzas preserva sus entidades y estados; aulas reutiliza asignaciones y calendario.

Las pruebas con PostgreSQL detectaron carreras en entrega de intentos y conciliación simultánea. Se corrigió la lectura después de esperar el bloqueo: no basta con bloquear una fila si un JOIN o una entidad administrada conserva un estado previo. También se serializó la agregación de notas por estudiante sin bloquear claves foráneas. Las regresiones ejecutan solicitudes paralelas contra la API real; la última ejecución pasó y ambas conciliaciones devolvieron el mismo pago. Las sugerencias bancarias se consultan en lote para evitar una consulta adicional por movimiento.

La zona de las funciones de partición de auditoría se fija según sus límites históricos, sin mover registros. Se restringió la declaración de importe variable a un cargo OTRO de tarifa cero aún sin pagos. Se añadieron compensación de archivos, idempotencia financiera, colas recuperables, fuentes bancarias en revisión y OCR incapaz de confirmar dinero.

V43–V47 se aplicaron en la instalación sintética. Los scripts heredados conservaron sus checksums; los documentos comerciales del usuario permanecieron intactos. La línea base frontend tenía 17 avisos de auditoría de dependencias; la versión comprobada reporta cero. Vite quedó en 6.4.5 y el override de minimatch corresponde a herramientas de desarrollo; se ejecutaron lint, contratos y build para comprobar compatibilidad.

La prueba Chromium validó edición, publicación, foco de modales, móvil, desconexión, recuperación con mismo plazo y nota oficial. El dry-run de Wrangler no publicó recursos. Se verificó respaldo/restauración PostgreSQL en una base sintética nueva. Los resultados detallados y las integraciones externas NO VERIFICADAS están en [PRUEBAS.md](PRUEBAS.md).

La documentación no declara una arquitectura hexagonal completa ni multitenencia compartida. Persisten acoplamientos históricos, algunos servicios extensos y pendientes dependientes de proveedores o política institucional; están enumerados en los documentos de cada módulo.
