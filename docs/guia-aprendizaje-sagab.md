# Guía de aprendizaje de SAGAB

## Cómo estudiar el proyecto

No empiece por las 28 entidades. Siga una petición completa: `LoginScreen` → `api/auth.ts` → `AuthController` → `AuthService` → `UsuarioRepository` → tablas `usuario/usuario_rol`. Después repita con una operación académica. El patrón se vuelve predecible y permite distinguir infraestructura de negocio.

Orden sugerido:

1. `compose.yaml`, `application.yml` y `frontend/nginx.conf` para ver el sistema desplegado.
2. `App.tsx`, `AuthenticatedApp.tsx`, `routing.ts` y `Sidebar.tsx` para roles/navegación.
3. `SecurityConfig`, `JwtAuthFilter`, `AuthService` y `GlobalExceptionHandler`.
4. Un módulo vertical: tareas/calificaciones es el más completo.
5. `01_schema.sql`, migraciones del módulo y auditoría.
6. Tests: muestran reglas que no siempre caben en comentarios.

## Qué hace cada capa y por qué existe

```mermaid
flowchart LR
  View[Vista: interacción/estado] --> API[API TS: contrato HTTP]
  API --> Controller[Controller: HTTP/validación/RBAC]
  Controller --> Service[Service: negocio/propiedad/transacción]
  Service --> Repository[Repository: consulta]
  Repository --> DB[(DB: integridad/auditoría)]
```

- **Vista:** presenta datos y solicita acciones. No decide si el usuario tiene autorización real.
- **API TypeScript:** único lugar para rutas, método, serialización y tipos.
- **Controller:** recibe HTTP, valida y declara roles; debe ser pequeño.
- **Service:** contiene reglas, ownership, locks, side effects y transacción.
- **Repository:** acceso a datos parametrizado; no debe conocer UI.
- **PostgreSQL:** último guardián de relación, unicidad y rango; triggers auditan.

## Qué ocurre al iniciar sesión

`LoginScreen.tsx` llama `login()` de `api/auth.ts`. `AuthController.login` captura IP/User-Agent y llama `AuthService.login`. Este bloquea la fila de usuario para que intentos concurrentes no pierdan el contador, valida estado/bloqueo y BCrypt, registra el evento y emite un JWT mínimo cuyo `sub` es el id. La respuesta separada contiene el perfil y `AuthService` ordena sus roles. El navegador guarda el token en `sessionStorage` y `App` muestra el destino inicial. En cada petición `JwtAuthFilter` valida firma, emisor, audiencia, tiempos, `sub` y `auth_version`; después carga estado, email y roles vigentes desde PostgreSQL.

Modificar este flujo exige pruebas de error genérico, bloqueo, cambio obligatorio, rotación de versión y rutas multirol. Nunca registre la clave o el token.

## Qué ocurre al crear un estudiante

La pantalla `MatriculaView.tsx` construye el formulario y usa `matriculas` en `api/sagab.ts`. `MatriculaController` limita la operación a administración. `MatriculaService` resuelve período/paralelo, valida duplicados/relaciones y crea representante/estudiante conforme al flujo vigente. PostgreSQL impone constraints y el trigger de auditoría registra cambios sin las cédulas redactadas por la función final. `MatriculaPdfService` puede producir la ficha.

Puntos de riesgo al modificarlo: datos de menores, campos opcionales, cuenta familiar no siempre creada (migración 35), año del paralelo y transacción de varias entidades.

## Qué ocurre con una calificación

El docente crea una `Tarea`; SAGAB genera `EntregaTarea` pendiente para la nómina. El estudiante/representante propio envía una vez. El docente revisa: `TareaService.revisar` hace `SELECT FOR UPDATE`, valida que no sea pendiente y que una nota existente no se cambie directamente. `CalificacionService.sincronizarDesdeActividades` reconstruye el agregado del estudiante/asignación/parcial. La UI consulta `libroAutomatico`. Si la nota debe cambiar, `SolicitudCambioNotaService` bloquea solicitud y entrega; secretaría resuelve.

```mermaid
stateDiagram-v2
  [*] --> PENDIENTE: tarea publicada
  PENDIENTE --> ENTREGADO: archivo válido antes del límite
  ENTREGADO --> REVISADO: docente califica
  REVISADO --> Solicitud: pide cambio
  Solicitud --> REVISADO: aprobada actualiza / rechazada conserva
```

No reactive el endpoint histórico de notas manuales sin reconciliarlo con este modelo.

## Qué ocurre al registrar asistencia

`AttendanceView` envía paralelo, fecha y marcas. `AsistenciaController` valida DTO y roles. `AsistenciaService` exige que el docente pertenezca al paralelo, rechaza fecha futura/duplicados y carga todos los estudiantes de una vez. Actualiza o crea registros, guarda el lote y ejecuta una consulta agregada de consecutivas para el paralelo. Las alertas de 3+ faltas injustificadas se devuelven a la vista y DECE puede consultarlas.

Al cambiar estados revise enum Java, enum SQL, reportes, color/texto de UI y definición exacta de “consecutiva”.

## Qué ocurre al enviar una notificación

Los services llaman `NotificacionService` con usuario/tipo/mensaje. El registro se guarda en PostgreSQL. `NotificacionController.mias` filtra por identidad autenticada y la campana consulta `notificaciones` en la API TS. Marcar como leída actualiza estado, no borra. Algunas notificaciones nacen de calendario, entrega o riesgo; no asuma que todas envían correo.

## Qué ocurre al generar un reporte

Papeletas y fichas del backend usan servicios PDF y devuelven bytes. Algunas exportaciones del dashboard usan jsPDF/html2canvas en el navegador. En ambos casos la vista crea una descarga. Un PDF debe generarse después de comprobar autorización del estudiante; el nombre del archivo no sustituye esa comprobación.

## Qué ocurre cuando una petición falla

Validación puede fallar antes del service. Una regla de negocio lanza `IllegalArgumentException`; un recurso ausente `NoSuchElementException`; una propiedad incorrecta `AccessDeniedException`. `GlobalExceptionHandler` los convierte en HTTP seguro. `api/client.ts` crea `ApiError`; la vista muestra toast/bloque de error. Un 401 termina la sesión. No atrape una excepción en service solo para devolver `null`.

## Archivos centrales

### ARCHIVO: `backend/src/main/java/.../config/SecurityConfig.java`

**Función:** cadena HTTP, CORS, headers y autenticación. **Dependencias:** filtro JWT/handler. **Quién lo usa:** todas las peticiones. **Si lo modifica:** puede abrir o cerrar toda la API. **Flujo:** request → reglas públicas → JWT → controller.

### ARCHIVO: `backend/src/main/java/.../middleware/JwtAuthFilter.java`

**Función:** validar Bearer y construir `Authentication`. **Dependencias:** JWT/usuarios. **Quién lo usa:** SecurityFilterChain. **Si lo modifica:** pruebe tokens vencidos, versión anterior, cuenta inactiva y claims inválidos.

### ARCHIVO: `backend/src/main/java/.../service/AuthService.java`

**Función:** login y cambio de clave. **Dependencias:** usuarios, BCrypt, JWT, eventos. **Si lo modifica:** puede afectar fuerza bruta y todas las sesiones.

### ARCHIVO: `backend/src/main/java/.../service/EstudianteService.java`

**Función:** nómina, propios y `esPropio`. **Quién lo usa:** calificaciones, asistencia, finanzas, tareas, materias y recursos. **Si lo modifica:** es un límite de seguridad transversal; escriba pruebas por cada rol.

### ARCHIVO: `backend/src/main/java/.../service/AsignacionDocenteService.java`

**Función:** catálogo/asignación y ownership docente. **Si lo modifica:** puede dar acceso a todos los estudiantes/archivos de un paralelo.

### ARCHIVO: `backend/src/main/java/.../service/TareaService.java`

**Función:** ciclo tarea–entrega–revisión–adjunto. **Dependencias:** storage, calificación, notificación. **Si lo modifica:** cuide locks, estado, fecha y compensación de archivos.

### ARCHIVO: `backend/src/main/java/.../service/CalificacionService.java`

**Función:** libro automático, agregación, consulta y papeleta. **Si lo modifica:** compare cálculo con reglas/constraints SQL y solicitudes de cambio.

### ARCHIVO: `backend/src/main/java/.../service/StorageService.java`

**Función:** disco/S3, claves, URLs temporales. **Si lo modifica:** pruebe traversal, firma vencida, config S3 parcial, content disposition y rollback.

### ARCHIVO: `frontend/src/api/client.ts`

**Función:** transporte único. **Quién lo usa:** toda API. **Si lo modifica:** puede romper JSON, multipart, 401 y todas las vistas.

### ARCHIVO: `frontend/src/app/AuthenticatedApp.tsx`

**Función:** layout, lazy routes y navegación autorizada. **Dependencias:** routing/sidebar/rol. **Si lo modifica:** pruebe cada rol y recarga de URL.

### ARCHIVO: `frontend/src/app/views/GradesView.tsx`

**Función:** libro automático, consulta, solicitudes y recursos. **Si lo modifica:** es una vista grande; separe componentes antes de añadir otra responsabilidad y no reactive el bloque manual inaccesible.

### ARCHIVO: `database/01_schema.sql`

**Función:** núcleo inicial. **Quién lo usa:** todas las migraciones. **Si lo modifica:** no arregla bases ya instaladas; cree una migración nueva.

### ARCHIVO: `database/03_auditoria.sql` y reemplazos posteriores

**Función:** bitácora/triggers. **Si lo modifica:** revise seguridad definidor, `search_path`, redacción, partición y permisos.

### ARCHIVO: `deploy/docker/init-db.sh`

**Función:** orden reproducible de migraciones limpias y rotación del rol DB. **Si lo modifica:** pruebe volumen nuevo; PostgreSQL no lo repite sobre volumen existente.

## Ejemplo: agregar “observación privada” a una entrega

1. Decida actor/privacidad: solo docente, nunca familia.
2. Migración Flyway `V42__...sql`: columna con longitud/nullable y comentario.
3. Campo en entidad, pero no en `EntregaResponse` familiar.
4. DTO específico de revisión con `@Size`.
5. Service lo guarda después de ownership/lock.
6. Response docente separada o proyección segura.
7. UI docente, no portal.
8. Tests prueban que endpoint familiar no lo serializa.
9. Actualice RF, referencia y auditoría si el dato debe registrarse.

## Cómo arreglar un bug sin crear otro

Reproduzca con un test; encuentre la capa donde se rompe la regla; verifique callers del helper (`rg`); aplique el cambio mínimo; agregue test negativo y positivo; ejecute suite/build; pruebe en PostgreSQL real si tocó consultas; revise el diff como atacante y como usuario; documente deuda residual.

## Mapa para convertirse en mantenedor

Domine primero autenticación/ownership, luego tarea→entrega→nota, después matrícula/catálogos y finalmente finanzas/DECE. Use los tests como especificación y las migraciones como historia. Cuando entienda una operación vertical de navegador a trigger, ya tiene el patrón para mantener el resto.
