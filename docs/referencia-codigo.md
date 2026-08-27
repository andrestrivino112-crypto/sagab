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
| Auditoría | `AuditoriaView` | `AuditoriaController` | consulta JDBC + `EventoSeguridadService` | esquema auditoria |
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
| `config/SecurityConfig.java` | CORS, headers, stateless y rutas | una regla demasiado amplia expone API |
| `config/PasswordConfig.java` | encoder BCrypt | no bajar costo ni cambiar hash sin migración |
| `config/AuditoriaContextAspect.java` | contexto usuario/IP por transacción | necesario para atribución de triggers |
| `middleware/JwtAuthFilter.java` | Bearer → usuario vigente/authorities | valida `auth_version`; prueba tokens revocados |
| `service/JwtService.java` | firma/claims/expiración | secreto mínimo 32 bytes; no aceptar algoritmo del token |
| `exception/GlobalExceptionHandler.java` | excepción → HTTP seguro | no revelar estado de cuenta/SQL/stack |

### Controllers (21)

`AuthController`, `DashboardController`, `MatriculaController`, `EstudianteController`, `PersonalController`, `AsignacionDocenteController`, `MateriaController`, `ParaleloController`, `CalificacionController`, `SolicitudCambioNotaController`, `TareaController`, `AsistenciaController`, `RecursoAcademicoController`, `FinanzasController`, `CalendarioController`, `MensajeController`, `NotificacionController`, `SeguimientoDeceController`, `AuditoriaController`, `SuperAdminController`, `StorageController`.

Responsabilidad común: ruta/método, validación y `@PreAuthorize`; delegar reglas al service. `StorageController` es público solo por token HMAC temporal y debe conservar descarga attachment/sandbox. Los POST/DELETE manuales de `CalificacionController` están `denyAll` por el modelo automático.

### Services (27)

- Seguridad: `AuthService`, `JwtService`, `EventoSeguridadService`, `SuperAdminService`.
- Identidad/catálogos: `EstudianteService`, `MatriculaService`, `PersonalService`, `AsignacionDocenteService`, `MateriaService`.
- Académico: `TareaService`, `CalificacionService`, `SolicitudCambioNotaService`, `AsistenciaService`, `RecursoAcademicoService`.
- Institucional: `CalendarioService`, `MensajeService`, `NotificacionService`, `SeguimientoDeceService`, `DashboardService`.
- Finanzas/documentos: `FinanzasService`, `PapeletaPdfService`, `MatriculaPdfService`, `StorageService`, `FileValidationService`.
- Auxiliares: servicios de fechas/contexto existentes en el paquete.

Puntos críticos: `EstudianteService.esPropio` se reutiliza transversalmente; `AsignacionDocenteService` define ownership; `TareaService` y solicitudes usan locks; storage y DB requieren compensación porque no comparten transacción.

### Repositories (27)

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

### Entidades (27) y relaciones

Núcleo de identidad: `Usuario` N:M `Rol`; `Usuario` puede relacionarse con `Docente`, `Representante` o `Estudiante`. Catálogo: `PeriodoAcademico`, `Paralelo`, `Materia`, `AsignacionDocente`. Académico: `Tarea` 1:N `EntregaTarea` y adjuntos; `Calificacion` agrega por estudiante/asignación/parcial; `SolicitudCambioNota` referencia entrega. Otros: `Asistencia`, finanzas, mensajes, notificaciones, calendario, recursos y DECE.

No serialice entidades. Cuidado con lazy fuera de transacción; use DTO/proyección/entity graph. Enums Java deben coincidir literalmente con tipos/checks SQL.

### DTO (18 contenedores)

`AuthDtos`, `MatriculaDtos`, `EstudianteDtos`, `PersonalDtos`, `AsignacionDocenteDtos`, `CalificacionDtos`, `TareaDtos`, `AsistenciaDtos`, `RecursoAcademicoDtos`, `FinanzasDtos`, `CalendarioDtos`, `MensajeDtos`, `NotificacionDtos`, `SeguimientoDeceDtos`, `DashboardDtos`, `SuperAdminDtos` y auxiliares. Los requests son el primer límite de tamaño, pero la BD debe conservar constraints equivalentes.

## API por familia

| Familia | Operaciones clave | Roles generales |
| --- | --- | --- |
| `/api/auth` | login, me, cambiar clave | login público; resto autenticado |
| `/api/super-admin` | listar/restablecer/estado/eliminar cuentas no privilegiadas; SUPER_ADMIN es permanente | SUPER_ADMIN |
| `/api/matriculas`, `/estudiantes` | crear, listar, propios, buscar, PDF | admin; propios por familia |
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

`POST /api/matriculas` crea matrícula, estudiante y cuenta `ESTUDIANTE` en la misma transacción. La cuenta nace inactiva y solo se habilita al completar el token de activación. En `ADMIN_LINK` la respuesta `no-store` contiene el enlace para entrega manual; en `EMAIL` contiene `null` y el listener envía por SMTP el código, usuario y enlace después del commit. `BOTH` ejecuta las dos entregas. `POST /api/super-admin/usuarios/{id}/restablecer-clave` sigue el mismo contrato para recuperar una cuenta pendiente. Ningún flujo usa la cédula como contraseña.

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
