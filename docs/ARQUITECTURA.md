# Arquitectura de SAGAB 3

Estado de implementación: rama `feat/sagab-3-arquitectura-automatizacion`. Ver [evidencia de pruebas](PRUEBAS.md) para distinguir código implementado de integraciones externas pendientes.

El frontend React/Vite y la API Spring Boot se construyen y despliegan por separado. React llama a la API mediante HTTP. PostgreSQL conserva el estado institucional.

| Ubicación | Capa | Responsabilidad |
| --- | --- | --- |
| `frontend/src` | Presentación | Formularios, navegación, filtros y vista previa de impresión. El cliente HTTP administra la sesión. |
| `backend/.../modules/<dominio>/controller` | API REST | Valida solicitudes, aplica permisos por rol y traduce el resultado a HTTP. |
| `backend/.../modules/<dominio>/service` | Negocio | Coordina reglas, propiedad del recurso y transacciones. |
| `backend/.../modules/<dominio>/{repository,entity,mapper}` | Persistencia y mapeo | Consulta PostgreSQL mediante JPA/Hibernate, MyBatis o JDBC parametrizado y proyecta los datos al contrato público. |
| `database/` | Base de datos | Esquemas, integridad, índices y migraciones de PostgreSQL. |

```mermaid
flowchart TB
  SPA[Frontend · React y TypeScript] -->|HTTPS /api| EDGE[Nginx o Worker]
  subgraph Backend [Backend · Spring Boot]
    C[API REST · controles de rol y DTO]
    S[Negocio · autorización y transacciones]
    R[Persistencia · JPA, MyBatis y JDBC]
    C --> S --> R
  end
  EDGE --> C
  R --> DB[(PostgreSQL)]
  DB --> AU[(auditoria)]
```

Cada módulo que expone DTO organiza las entradas en `dto/request` y las salidas en `dto/response`. Los tipos de valor que se usan en ambas direcciones, como las opciones de una pregunta, viven en el paquete `dto` del módulo.

En matrículas, `MatriculaController` delega el alta a `MatriculaService` y las consultas, cambios de ficha y retiros a `GestionMatriculaService`. El servicio consulta la interfaz `ConsultaMatriculaMapper`. Su XML enlaza valores mediante `#{}` y elige entre órdenes predefinidos con `choose`, `when` y `otherwise`. `MatriculaMapper` convierte la proyección de ficha para los consumidores actuales e históricos.

La plantilla JSP/JSTL forma parte de la exportación de documentos de la API. El WAR ejecutable incluye Tomcat y la plantilla bajo `WEB-INF`. React solicita el documento autenticado y abre la vista de impresión. Los directorios de construcción del backend y del frontend son independientes.

El mismo backend atiende API y tareas programadas. Las colas de evaluaciones, trabajos financieros, recordatorios de clases y análisis OCR mantienen estado/reintentos en PostgreSQL. Los procesos sensibles se bloquean dentro de transacciones; un reinicio no vuelve a iniciar un examen ni autoriza reutilizar un movimiento bancario.

```mermaid
flowchart LR
  identity[identity · usuarios y acceso] --> academic[academic · asignaciones]
  students[students · matrícula] --> academic
  evaluations[evaluations] --> bridge[EvaluationAcademicBridge]
  bridge --> activities[activities · tarea y entrega canónica]
  bridge --> grades[grades · libro y solicitudes]
  grades --> activities
  virtual[virtualclassrooms] --> access[AcademicAccess · contrato público]
  access --> academic
  calendar[calendar] --> virtual
  calendar --> evaluations
  payments[payments] --> students
  evaluations --> notifications[notifications]
  payments --> notifications
  virtual --> notifications
```

Además se conservan `teachers`, `attendance`, `resources`, `dece`, `reports`, `audit` y `storage`; `security`, `config` y `shared` reúnen responsabilidades transversales. El frontend conserva las pantallas existentes y añade `src/features/evaluations`, `payments` y `virtual-classrooms`, todas sobre el cliente `src/api/client.ts`.

## Qué significa SOLID aquí

SOLID son principios para repartir responsabilidades y dependencias; no son una arquitectura ni una librería.

| Principio | Aplicación concreta | Límite actual |
| --- | --- | --- |
| S: responsabilidad única | El controller traduce HTTP; el service autoriza y coordina; el repository consulta. `BankCsvParser` valida archivos; el proveedor OCR extrae sugerencias. Auditoría ya no ejecuta JDBC desde su controller. | `TareaService`, `FinanzasService` y algunas vistas históricas aún concentran bastante lógica. |
| O: abierto a extensión | Los adaptadores de vídeo y OCR se sustituyen mediante sus contratos. Los correctores están separados por tipo y no modifican el libro de notas. | Agregar un nuevo tipo de pregunta aún requiere actualizar enum, validación, registro del corrector y UI. No hay un sistema dinámico de plugins. |
| L: sustitución | Los consumidores de `VideoconferenciaProvider` y `ReceiptOcrProvider` trabajan con el contrato, sin necesitar el cliente concreto. | Solo hay un adaptador productivo de cada proveedor; los demás son alternativas documentadas, no implementaciones verificadas. |
| I: interfaces específicas | `AcademicAccess`, `StudentDirectory`, `IdentityDirectory` y `AulasVirtualesAgenda` exponen operaciones acotadas. | Persisten dependencias históricas entre entidades y servicios de módulos. |
| D: inversión de dependencias | Los servicios reciben contratos/proveedores por constructor y se prueban con dobles. Los módulos nuevos evitan repositorios internos ajenos mediante fachadas/puentes. | El dominio histórico sigue ligado a JPA y Spring; no se declara arquitectura hexagonal completa. |

La elección reduce el impacto de cambios sin duplicar el negocio existente. Por ejemplo, una evaluación crea una actividad y una entrega oficial por alumno; el cálculo vigente del libro consume esa entrega, igual que las tareas tradicionales. Una integración OCR no conoce una operación para aprobar pagos.

## Integridad y aislamiento

- Escala vigente **1–10**, promedio simple de actividades revisadas. Se preservan las tres columnas históricas y sus pesos; el promedio sincronizado en las tres no altera el resultado vigente. Puntajes internos de preguntas ponderan esa evaluación, no su peso frente a otras actividades.
- Bloqueo de entrega/intento y refresco tras esperar el lock; bloqueo `FOR NO KEY UPDATE` del estudiante para serializar el agregado sin bloquear claves foráneas de entregas.
- Clave idempotente por registro manual y movimiento bancario único. El saldo resta solamente pagos aprobados.
- Las respuestas correctas no se incluyen en DTO de alumno antes del cierre. Una revisión humana pendiente impide consolidar nota definitiva.
- Una institución por despliegue/base de datos y secretos propios. **No existe multitenencia en una base compartida**. Compartir una instalación entre instituciones requeriría identificador institucional, políticas y pruebas adicionales.
- JWT, respuestas de examen, comprobantes y claves privadas no forman parte de logs ni archivos de ejemplo.

Las pruebas de arquitectura impiden repositorios en controllers, SQL en servicios y reintroducción de paquetes globales. No sustituyen la revisión semántica de autorización, transacciones y consultas.

## Migraciones

Los 36 scripts heredados conservan sus checksums y el orden de `deploy/docker/init-db.sh`. Flyway aplica V37–V42 existentes y las nuevas V43–V48. `ddl-auto=validate` valida el resultado. Nunca ejecutar `clean`, reescribir una migración aplicada ni borrar volúmenes para actualizar. La evolución posterior debe usar V49 o superior.
