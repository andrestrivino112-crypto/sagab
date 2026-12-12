# Referencia de código SAGAB

Esta referencia es un inventario orientado a mantenimiento, no documentación generada. Las rutas Java se abrevian desde `backend/src/main/java/ec/edu/bellini/sagab/`.

## Mapa de módulos

| Módulo | Frontend | Controller | Service principal | Persistencia |
| --- | --- | --- | --- | --- |
| Sesión | `LoginScreen`, `CambiarClaveScreen`, `api/auth.ts` | `AuthController` | `AuthService`, `JwtService` | usuario, rol, refresh_token, evento_seguridad |
| Dashboard | `DashboardView`, `AdminDashboard` | `DashboardController` | `DashboardService` | proyecciones agregadas |
| Matrícula | `MatriculaView`, `EstudiantesMatriculadosView` | `MatriculaController`, `EstudianteController` | `MatriculaService`, `MatriculaPdfService`, `EstudianteService` | estudiante, representante, paralelo, periodo |
| Personal/clases | `PersonalView`, hooks de asignación | `PersonalController`, `AsignacionDocenteController` | `PersonalService`, `AsignacionDocenteService` | usuario, docente, asignacion_docente |
| Académico | `GradesView` | `CalificacionController`, `SolicitudCambioNotaController` | `CalificacionService`, `SolicitudCambioNotaService`, `PapeletaPdfService` | calificacion, tarea, entrega, solicitud |
| Deberes | `TareasView`, portal familiar | `TareaController` | `TareaService` | tarea, entrega_tarea, tarea_adjunto |
| Asistencia | `AttendanceView`, portal, alertas | `AsistenciaController` | `AsistenciaService` | asistencia |
| Recursos | `GradesView`, `MisMateriasView` | `RecursoAcademicoController` | `RecursoAcademicoService` | recurso_academico/storage |
| Finanzas | `FinancialView`, portal | `FinanzasController` | `FinanzasService` | rubro, obligacion_pago, pago |
| Calendario | `CalendarView` | `CalendarioController` | `CalendarioService` | evento/adjunto, tareas y recursos fechados |
| Mensajes | `MensajesInstitucionalesView`, portal | `MensajeController` | `MensajeService` | mensaje, destinatario |
| Notificaciones | `TopBar`, portal | `NotificacionController` | `NotificacionService` | notificacion |
| DECE | `DeceSeguimientoView`, `DeceAlertasView` | `SeguimientoDeceController` | `SeguimientoDeceService` | seguimiento/historial/mensaje |
| Auditoría | `AuditoriaView` | `AuditoriaController` | `AuditoriaService`, `EventoSeguridadService` y repositorios JDBC | esquema auditoria |
| Cuentas | `GestionCuentasView` | `SuperAdminController` | `SuperAdminService` | usuario, usuario_rol, refresh_token |
| Archivos | `FileUpload` y consumidores | `StorageController` | `StorageService`, `FileValidationService` | volumen local o S3/R2 |

## Frontend

### Entrada, rutas y sesión

| Archivo | Qué hace / quién lo usa | Dependencias y consideraciones |
| --- | --- | --- |
| `frontend/src/main.tsx` | monta React y estilos | debe seguir siendo mínimo; errores globales pertenecen a App/fallback |
| `app/App.tsx` | login, restauración `/me`, cambio obligatorio y lazy app | depende de auth/client; un 401 debe limpiar sesión |
| `app/AuthenticatedApp.tsx` | layout/rutas protegidas/pantallas diferidas | revisar todos los roles al agregar pantalla |
| `app/routing.ts` | destino inicial seguro por rol | representante/estudiante entran al portal; DECE a seguimiento |
| `app/types.ts` | unión `Screen` | actualizar junto con sidebar/rutas |
| `app/components/Sidebar.tsx` | catálogo de navegación y matriz visible | no es control de seguridad; sincronizar con backend |
| `api/client.ts` | `fetch` central, Bearer, JSON/FormData/blob y `ApiError` | no duplicar clientes; no loggear token |
| `api/auth.ts` | tipos de rol y endpoints de sesión | prioridad viene ordenada desde backend |
| `api/sagab.ts` | contratos de dominio | cualquier cambio exige DTO/controller compatible |

### Componentes compartidos

- `Btn.tsx`, `Badge.tsx`, `EmptyState.tsx`: vocabulario visual. Preserve foco/disabled/semántica.
- `Modal.tsx`: diálogo, overlay y confirmaciones. Pruebe teclado/cierre antes de acciones destructivas.
- `TopBar.tsx`: encabezado, notificaciones y menú móvil; consume API de notificaciones.
- `FileUpload.tsx`: UX de selección/tamaño; la seguridad real está en backend.
- `KpiCard.tsx`: tarjetas del dashboard; evite renders/props ambiguos.
- `ClaseActivaDocente.tsx`: contexto visible de asignación; evita operar sobre una clase equivocada.
- `MaterialSemanalPanel.tsx`: recursos por semana; usa API de recursos.
- `ViewFallback.tsx`, `AeroBackdrop.tsx`: carga/error visual de pantallas.

### Hooks/utilidades

| Archivo | Responsabilidad | Cuidado al modificar |
| --- | --- | --- |
| `hooks/useAsignaciones.ts` | carga opciones y selección de asignación | cancelar/ignorar respuestas obsoletas; multirol |
| `hooks/useDebouncedSearch.ts` | búsqueda diferida | longitud mínima, cleanup y resultados viejos |
| `contextoDocente.ts` | estado de clase compartido | no convertirlo en almacén global genérico |
| `helpers.ts` | formato/cálculos UI históricos | el cálculo definitivo pertenece a backend/DB |
| `paymentConfig.ts` | etiquetas/estados financieros | sincronizar enums del backend |

### Vistas

- `LoginScreen.tsx` / `CambiarClaveScreen.tsx`: autenticación y rotación.
- `DashboardView.tsx` / `AdminDashboard.tsx`: KPIs, drilldowns y exportación; chunks más pesados.
- `MatriculaView.tsx` / `EstudiantesMatriculadosView.tsx`: alta y nómina/PDF.
- `PersonalView.tsx`: creación/listado de personal y asignaciones.
- `GradesView.tsx`: libro automático, consulta, papeleta, solicitudes y recursos; candidato a dividir.
- `TareasView.tsx`: publicar/editar/eliminar tareas, adjuntos y revisar entregas.
- `AttendanceView.tsx`: registro diario de paralelo.
- `FinancialView.tsx`: obligaciones/pagos/comprobantes.
- `CalendarView.tsx`: eventos institucionales y adjuntos.
- `MensajesInstitucionalesView.tsx`: mensajes administrativos/docentes.
- `ParentPortal.tsx` / `MisMateriasView.tsx`: datos propios de representante/estudiante.
- `DeceSeguimientoView.tsx` / `DeceAlertasView.tsx`: acceso exclusivo DECE.
- `AuditoriaView.tsx`: consultas paginadas de solo lectura.
- `GestionCuentasView.tsx`: acciones sensibles exclusivas SUPER_ADMIN.

Todas deben mantener cuatro estados: carga, error, vacío y datos. Las rutas invisibles deben seguir protegidas en API.

## Backend

### Configuración y middleware

| Archivo | Función | Riesgo/flujo |
| --- | --- | --- |
| `security/SecurityConfig.java` | CORS, headers, stateless y rutas | una regla demasiado amplia expone API |
| `config/PasswordConfig.java` | encoder BCrypt | no bajar costo ni cambiar hash sin migración |
| `shared/audit/AuditoriaContextAspect.java` | contexto usuario/IP por transacción | necesario para atribución de triggers |
| `security/filter/JwtAuthFilter.java` | Bearer → usuario vigente/authorities | valida `auth_version`; prueba tokens revocados |
| `modules/identity/service/JwtService.java` | firma/claims/expiración | secreto mínimo 32 bytes; no aceptar algoritmo del token |
| `shared/exception/GlobalExceptionHandler.java` | excepción → HTTP seguro | no revelar estado de cuenta/SQL/stack |

### Controllers conservados

`AuthController`, `DashboardController`, `MatriculaController`, `EstudianteController`, `PersonalController`, `AsignacionDocenteController`, `MateriaController`, `ParaleloController`, `CalificacionController`, `SolicitudCambioNotaController`, `TareaController`, `AsistenciaController`, `RecursoAcademicoController`, `FinanzasController`, `CalendarioController`, `MensajeController`, `NotificacionController`, `SeguimientoDeceController`, `AuditoriaController`, `SuperAdminController`, `StorageController`.

Responsabilidad común: ruta/método, validación y `@PreAuthorize`; delegar reglas al service. `StorageController` es público solo por token HMAC temporal y debe conservar descarga attachment/sandbox. Los POST/DELETE manuales de `CalificacionController` están `denyAll` por el modelo automático.

### Services históricos principales

- Seguridad: `AuthService`, `JwtService`, `EventoSeguridadService`, `SuperAdminService`.
- Identidad/catálogos: `EstudianteService`, `MatriculaService`, `PersonalService`, `AsignacionDocenteService`, `MateriaService`.
- Académico: `TareaService`, `CalificacionService`, `SolicitudCambioNotaService`, `AsistenciaService`, `RecursoAcademicoService`.
- Institucional: `CalendarioService`, `MensajeService`, `NotificacionService`, `SeguimientoDeceService`, `DashboardService`.
- Finanzas/documentos: `FinanzasService`, `PapeletaPdfService`, `MatriculaPdfService`, `StorageService`, `FileValidationService`.
- Auxiliares: servicios de fechas/contexto existentes en el paquete.

Puntos críticos: `EstudianteService.esPropio` se reutiliza transversalmente; `AsignacionDocenteService` define ownership; `TareaService` y solicitudes usan locks; storage y DB requieren compensación porque no comparten transacción.

### Repositories históricos principales

Cada entidad principal tiene `JpaRepository`. Repositorios con lógica especial:

- `UsuarioRepository`: locks, búsqueda paginada de cuentas, roles y revocación.
- `EntregaTareaRepository`: lock de revisión/entrega, lotes de actividades.
- `AsistenciaRepository`: consecutivas por alumno/paralelo y reporte proyectado.
- `CalificacionRepository`: upsert lógico/búsquedas/reportes.
- `EstudianteRepository`: roster, búsqueda, matrícula y proyecciones.
- `ObligacionPagoRepository`: estados, dashboards e índices compatibles.
- `RecursoAcademicoRepository`: entity graphs/calendario.
- `SolicitudCambioNotaRepository`: locks y filtros de pendientes.

Al modificar una query, revise nulls, cardinalidad, filtro de período/activo, ownership aplicado por el service, índices y una prueba PostgreSQL.

### Entidades históricas y relaciones

Núcleo de identidad: `Usuario` N:M `Rol`; `Usuario` puede relacionarse con `Docente`, `Representante` o `Estudiante`. Catálogo: `PeriodoAcademico`, `Paralelo`, `Materia`, `AsignacionDocente`. Académico: `Tarea` 1:N `EntregaTarea` y adjuntos; `Calificacion` agrega por estudiante/asignación/parcial; `SolicitudCambioNota` referencia entrega. Otros: `Asistencia`, finanzas, mensajes, notificaciones, calendario, recursos y DECE.

No serialice entidades. Cuidado con lazy fuera de transacción; use DTO/proyección/entity graph. Enums Java deben coincidir literalmente con tipos/checks SQL.

### DTO por dirección

Cada módulo organiza los contratos de entrada en `dto/request` y los de salida en `dto/response`. Por ejemplo, `students/dto/request/ConsultaMatriculasRequest` valida filtros y límites, y `students/dto/response/MatriculaResumenResponse` define los campos de la nómina. `shared/dto/response/PaginaResponse` unifica los metadatos de paginación.

## API por familia

| Familia | Operaciones clave | Roles generales |
| --- | --- | --- |
| `/api/auth` | login, me, cambiar clave | login público; resto autenticado |
| `/api/super-admin` | listar/restablecer/estado/eliminar cuentas no privilegiadas; SUPER_ADMIN es permanente | SUPER_ADMIN |
| `/api/v1/matriculas`, `/estudiantes` | alta, consulta, edición de ficha, retiro, búsqueda paginada, propios y PDF | admin; propios por familia |
| `/api/asignaciones` | mías, catálogo, CRUD | docente consulta propia; admin CRUD |
| `/api/tareas` | CRUD, entregar, revisar, adjuntos/descarga | ownership según operación |
| `/api/calificaciones` | libro, consulta, estudiante, papeleta | docente/admin/familia según ruta |
| `/api/calificaciones/solicitudes` | solicitar, listar, resolver | docente solicita; admin resuelve |
| `/api/asistencia` | registrar, paralelo, consecutivas, propio, reporte | docente/admin/DECE/familia según ruta |
| `/api/recursos-academicos` | listar, publicar, editar, borrar, descargar | docente dueño; familia propia |
| `/api/finanzas` | obligaciones, rubros, pagos/comprobantes | admin; familia propia |
| `/api/calendario` | consultar y CRUD/adjuntos | todos consultan; admin modifica |
| `/api/mensajes`, `/notificaciones` | bandejas, envíos y lectura | autenticado con restricciones |
| `/api/dece/seguimientos` | expediente/historial/mensajes | DECE |
| `/api/auditoria` | cambios/eventos/historial | AUDITOR/ADMIN/SUPER_ADMIN |
| `/api/dashboard` | resumen/promedio/administrativo | roles declarados |
| `/api/storage/local/{token}` | objeto temporal opaco | token HMAC, sin Bearer |

### API de inscripción y matrícula

Secretaría (`ADMIN`) y `SUPER_ADMIN` gestionan las matrículas. El identificador de la ruta es el `idEstudiante` que devuelve el alta.

| Método y ruta | Contrato |
| --- | --- |
| `POST /api/v1/matriculas` | Recibe `MatriculaRequest` con estudiante, paralelo, representante y documentos. Responde `201`, con `Location`, código y datos de activación. |
| `POST /api/v1/matriculas/importaciones` | Matrícula masiva por CSV (`multipart/form-data`, campo `archivo`). Responde `201` `no-store` con `total` y `matriculas`. Ver el formato más abajo. |
| `GET /api/v1/matriculas` | Devuelve `contenido`, `pagina`, `tamano`, `totalElementos` y `totalPaginas`. Cada fila contiene los campos de identificación y contacto que muestra la nómina. |
| `GET /api/v1/matriculas/{id}` | Devuelve la ficha completa de una matrícula activa, incluidos los datos familiares de las fichas históricas. |
| `PUT /api/v1/matriculas/{id}` | Reemplaza dirección, contacto de emergencia, teléfono del estudiante, institución de procedencia, tipo de sangre y condición médica. Dirección y contacto de emergencia son obligatorios. Devuelve la ficha actualizada. |
| `DELETE /api/v1/matriculas/{id}` | Retira la matrícula con baja lógica. Revoca sesiones y enlaces pendientes de su cuenta estudiantil y conserva el historial académico y financiero. Responde `204`, también al repetir el retiro. |

#### Matrícula masiva por CSV

El archivo termina en `.csv`, está en UTF-8, pesa hasta 200 KB y contiene de 1 a 100 estudiantes. El separador es coma o punto y coma. La cabecera usa, en este orden, los nombres de los campos de `MatriculaRequest`; hay un ejemplo con datos ficticios en `frontend/public/ejemplo-matriculas.csv`. `fechaNacimiento` usa `AAAA-MM-DD`; `documentos` lleva `cedula_est|partida|foto|conducta`; `institucionProcedencia`, `telefonoEstudiante`, `tipoSangre` y `condicionMedica` pueden quedar vacíos. El paralelo (`nivel`, `seccion`, `anioLectivo`) debe existir.

Cada fila sigue las mismas reglas y efectos que el alta individual, incluida la activación de la cuenta. Todo el archivo se procesa en una transacción: si una fila falla se responde `400` (o `409` ante un conflicto concurrente) y no se guarda ninguna matrícula. Los correos se envían solo después del commit. Solo crea matrículas nuevas; no actualiza fichas existentes.

#### Matrícula masiva por SOAP

Servicio de ejemplo, contrato primero, en `modules/students/soap/` (`config`, `endpoint`, `dto`, `mapper`, `exception`). Comparte la interfaz `ImportacionMatriculas` con la carga CSV, por lo que aplica las mismas reglas.

| Elemento | Valor |
| --- | --- |
| WSDL (público, sin datos) | `GET /api/soap/matriculas.wsdl` |
| Operación | `POST /api/soap`, SOAP 1.1 (`text/xml`) |
| Autorización | `Authorization: Bearer <JWT>` de `ADMIN` o `SUPER_ADMIN` |
| Contrato | `backend/src/main/resources/soap/matriculas.xsd` |
| Ejemplo | `docs/ejemplos/importar-matriculas.soap.xml` y `docs/ejemplos/probar-soap.sh` |

Admite de 1 a 100 elementos `estudiante`, cada uno con cuatro elementos `documento`. Es todo o nada. Los errores de validación llegan como `SOAP Fault` (HTTP 500, según SOAP 1.1) e indican el estudiante; la falta de sesión o de rol responde `401`/`403` en JSON antes de llegar al servicio. Un XML mal formado o con `DOCTYPE` se rechaza con `400`. La dirección publicada en el WSDL sale de `sagab.public-url`.

La operación `cargarMatriculasMasivas`, solo para pruebas de capacidad, está deshabilitada salvo `SAGAB_SOAP_CARGA_MASIVA=true` (máximo `SAGAB_SOAP_CARGA_MAXIMO`, 100000 por defecto). Registra fichas sin cuentas; ver `docs/ejemplos/carga-masiva/LEEME.md`.

Ejemplo de consulta del curso y paralelo del período activo:

```http
GET /api/v1/matriculas?curso=CI%20Curso&paralelo=A&orden=NOMBRE&pagina=0&tamano=20
```

`q` busca texto literal en nombres, códigos, identificación, curso y representante. `anioLectivo` permite seleccionar otro año. `orden` admite `CURSO` (predeterminado), `NOMBRE` y `RECIENTES`. La primera página es 0 y el tamaño permitido es de 1 a 100, con 20 por defecto. Los límites, filtros y desempate por identificador se aplican en PostgreSQL. Una página fuera del último resultado devuelve una lista vacía con el total de coincidencias.

Ejemplo de cuerpo para actualizar la ficha:

```json
{
  "direccion": "Dirección de ejemplo",
  "contactoEmergencia": "Contacto de ejemplo",
  "telefonoEstudiante": "",
  "institucionProcedencia": null,
  "tipoSangre": "O+",
  "condicionMedica": null
}
```

El resumen administrativo acepta `GET /api/dashboard/administrativo?limite=5`. El límite controla cuántas matrículas, eventos y mensajes recientes se muestran por bloque y admite valores de 1 a 20.

`POST /api/v1/matriculas` crea matrícula, estudiante y cuenta `ESTUDIANTE` en la misma transacción. La cuenta nace inactiva y solo se habilita al completar el token de activación. En `ADMIN_LINK` la respuesta `no-store` contiene el enlace para entrega manual; en `EMAIL` contiene `null` y el listener envía por SMTP el código, usuario y enlace después del commit. `BOTH` ejecuta las dos entregas. `POST /api/super-admin/usuarios/{id}/restablecer-clave` sigue el mismo contrato para recuperar una cuenta pendiente. Ningún flujo usa la cédula como contraseña.

`PasswordPolicyService` es la validación definitiva de toda contraseña nueva: acepta entre 8 y 64 caracteres, normaliza Unicode a NFC, evita el truncamiento de BCrypt por encima de 72 bytes y rechaza claves comunes, repetitivas o derivadas de datos de la cuenta. Los DTO y las dos pantallas de creación de credenciales mantienen los mismos límites.

## Base de datos

### Scripts y migraciones

- `01_schema.sql`: tablas/enums base.
- `02_indices.sql`: índices iniciales.
- `03_auditoria.sql`: esquema y triggers base.
- `04_roles_bd.sql`: mínimo privilegio y matriz RBAC.
- `06`, `09`, `12`–`23`, `25`–`31`, `33`–`36`: evolución estructural por módulo.
- `32_catalogo_academico_2025_2026.sql`: catálogo mínimo, ejecutado antes de rubros 18.
- `05`, `08`, `11`, `24`: datos demo opcionales.
- `07`, `10`: datos nominales/manuales; no producción automática.

El orden fuente está en `deploy/docker/init-db.sh` y `database/setup_db.sh`. `ON_ERROR_STOP` evita instalación parcialmente exitosa.

### Relaciones principales

```mermaid
erDiagram
  USUARIO }o--o{ ROL : usuario_rol
  USUARIO ||--o| DOCENTE : perfil
  USUARIO ||--o| REPRESENTANTE : perfil
  USUARIO ||--o| ESTUDIANTE : perfil
  REPRESENTANTE ||--o{ ESTUDIANTE : representa
  PARALELO ||--o{ ESTUDIANTE : agrupa
  DOCENTE ||--o{ ASIGNACION_DOCENTE : dicta
  MATERIA ||--o{ ASIGNACION_DOCENTE : materia
  PARALELO ||--o{ ASIGNACION_DOCENTE : recibe
  ASIGNACION_DOCENTE ||--o{ TAREA : publica
  TAREA ||--o{ ENTREGA_TAREA : genera
  ESTUDIANTE ||--o{ ENTREGA_TAREA : envia
  ESTUDIANTE ||--o{ CALIFICACION : obtiene
  ESTUDIANTE ||--o{ ASISTENCIA : registra
  ESTUDIANTE ||--o{ OBLIGACION_PAGO : adeuda
  OBLIGACION_PAGO ||--o{ PAGO : recibe
```

### Índices/constraints

Se usan únicos para identidades y claves académicas, checks 1–10/estados/montos, índices por FK/filtros, parciales para riesgo/pendientes y agregados de dashboard. No agregue un índice por intuición: mida volumen/selectividad y costo de escritura.

### Auditoría

Triggers capturan INSERT/UPDATE/DELETE de tablas sensibles, usan `sagab.usuario_app`/IP y redactan campos definidos. La tabla se particiona por fecha. Cambiar una tabla auditada puede exigir actualizar trigger/función y política de retención.

## Configuración e infraestructura

- `backend/src/main/resources/application.yml`: datasource, JWT, CORS, storage, uploads, mail y logs.
- `frontend/vite.config.ts`: dev/proxy/build.
- `frontend/nginx.conf`: SPA fallback, `/api` proxy, límites y headers.
- `compose.yaml`: DB, API, web y volúmenes; secretos obligatorios.
- `deploy/docker/init-db.sh`: legado limpio v36 + rotación inicial de `sagab_app`; Flyway V37+ se ejecuta después como tarea separada.
- `.env.example`: contrato de secretos local.
- `backend/Dockerfile`, `frontend/Dockerfile`: builds multi-stage.

## Consideraciones de modificación

1. Un campo nuevo cruza migración→entidad→DTO→service→API TS→vista→test→docs.
2. Un rol nuevo cruza SQL matriz→Security→services→auth type→routing/sidebar→tests.
3. Un archivo nuevo cruza validación real→storage→autorización→descarga opaca→cleanup.
4. Un estado nuevo cruza enum SQL/Java→queries→frontend→reportes→auditoría.
5. Una consulta por ID siempre exige propiedad además de rol.


## Inventario adicional SAGAB 3

El listado de clases histórico anterior describe las responsabilidades conservadas. La ubicación vigente es `modules/<dominio>/<capa>`. Los módulos son identity, students, teachers, academic, grades, activities, attendance, payments, calendar, notifications, resources, dece, reports, audit, storage, evaluations y virtualclassrooms. Las entidades se encuentran en `entity`, los filtros en `security/filter` y la auditoría contextual en `shared/audit`.

| Entrada | Código principal | Contrato mantenido |
| --- | --- | --- |
| Evaluaciones | `modules/evaluations/{controller,service,repository,integration}` | [MODULO_EVALUACIONES.md](MODULO_EVALUACIONES.md) |
| Pensiones y bancos | `modules/payments/service/PaymentAutomationService.java`, `PaymentJobsService`, `ReceiptAnalysisService` | [AUTOMATIZACION_PENSIONES.md](AUTOMATIZACION_PENSIONES.md) |
| Clases privadas | `modules/virtualclassrooms/service/AulaVirtualService.java`, `VideoconferenciaProvider` | [AULAS_VIRTUALES.md](AULAS_VIRTUALES.md) |
| Fachadas públicas | `AcademicAccess`, `StudentDirectory`, `IdentityDirectory`, `AulasVirtualesAgenda` | [ARQUITECTURA.md](ARQUITECTURA.md) |
| Frontend por funcionalidad | `frontend/src/features/{evaluations,payments,virtual-classrooms}` | Usa `src/api/client.ts`; sin cliente JWT duplicado. |
| Borde Cloudflare | `frontend/cloudflare/worker.mjs`, `frontend/wrangler.jsonc` | [DESPLIEGUE_CLOUDFLARE.md](DESPLIEGUE_CLOUDFLARE.md) |
| Aceptación real | `scripts/verify-sagab3.py`, `frontend/scripts/sagab3-browser.test.mjs` | [PRUEBAS.md](PRUEBAS.md) |

No importe repositories privados de otros módulos nuevos desde sus services: use el puente/fachada. `ArchitectureTest` vigila estas dependencias, la separación de persistencia y los paquetes funcionales.
