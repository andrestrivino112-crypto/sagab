# Evaluaciones interactivas

Docente propietario y SUPER_ADMIN crean y revisan evaluaciones. Estudiantes activos del curso responden; representantes consultan los resúmenes de sus representados. ADMIN conserva su función de Secretaría y no recibe permisos de autoría de evaluaciones.

El constructor permite borradores con guardado automático, secciones, puntos, preguntas obligatorias, orden con teclado o arrastre, duplicación, plantillas, importación desde evaluaciones anteriores y vista previa. Al publicar se fija el contenido para preservar la corrección de intentos ya iniciados. Para cambiarlo se duplica una nueva versión. Las imágenes importadas deben adjuntarse nuevamente para conservar su ámbito de autorización.

| Tipo | Respuesta y corrección |
| --- | --- |
| OPCION_UNICA | Una opción; coincidencia exacta de identificador. |
| SELECCION_MULTIPLE | Conjunto exacto, sin crédito parcial. |
| VERDADERO_FALSO | Una de dos opciones. |
| RESPUESTA_CORTA | Una de las cadenas aceptadas. |
| RESPUESTA_LARGA | Valoración docente. |
| COMPLETAR | Una respuesta por espacio, en orden. |
| RELACIONAR | Pares izquierda:derecha exactos. |
| ORDENAR | Secuencia completa exacta. |
| IMAGEN | Imagen privada con selección única. |
| ARCHIVO | Archivo privado y valoración docente. |
| FORMULA | Notación textual/Unicode y respuestas exactas aceptadas. No evalúa equivalencias algebraicas. |

Se normalizan Unicode NFC y espacios externos en respuestas textuales; la distinción de mayúsculas es configurable. Una pregunta vacía vale cero; una respuesta abierta no vacía requiere revisión. El total por evaluación no supera 999,99 puntos. La nota es `max(1, redondear(10 * puntos / total, 2))`, para respetar la escala heredada. No se introduce escala cero.

## Tiempo, recuperación y publicación

El servidor fija `iniciadoEn` y `venceEn = min(inicio + duración, cierre)`. Volver a entrar devuelve el mismo intento y plazo. La solicitud inicial lleva un UUID para recuperar un inicio cuya respuesta HTTP se perdió. Las respuestas usan revisión optimista; un conflicto devuelve 409 para evitar sobrescribir cambios concurrentes. El servidor rechaza respuestas posteriores al vencimiento y corrige lo guardado.

El navegador guarda después de cambios, muestra el estado de guardado, mantiene un borrador en `sessionStorage` por alumno/intento y reintenta al volver la conexión. Un borrador local no prorroga el plazo; solo las respuestas aceptadas por el servidor pueden corregirse. Al cerrar sesión se eliminan estos borradores.

Hay entre uno y cinco intentos. Se consolida el **mejor intento completamente revisado**, cuando se agotan los intentos, el alumno finaliza expresamente o se cierra la evaluación. Si queda una revisión humana pendiente, no se publica una nota incompleta. Políticas de publicación: INMEDIATO, AL_CIERRE o MANUAL. La clave correcta solo se revela después del cierre y si el docente lo autorizó, incluso cuando la nota ya es visible.

```mermaid
sequenceDiagram
  participant D as Docente
  participant A as API
  participant E as Estudiante
  participant B as PostgreSQL
  D->>A: Crea y publica evaluación
  A->>B: Evaluación + tarea + entregas canónicas
  E->>A: Inicia con UUID
  A->>B: Intento y vencimiento persistidos
  E->>A: Guarda respuestas con revisión
  E->>A: Entrega
  A->>B: Corrección objetiva y pendientes humanos
  D->>A: Revisa pendientes si existen
  A->>B: Consolida entrega oficial + sincroniza libro
```

Se reutilizan `Tarea`, `EntregaTarea`, notificaciones y `CalificacionService`. Las pantallas de tareas filtran las evaluaciones; los endpoints tradicionales rechazan editar, borrar o revisar esas actividades. Las solicitudes autorizadas de cambio de nota siguen siendo el mecanismo histórico de corrección: un cron posterior no sobrescribe una entrega oficial ya consolidada.

## Pruebas a mano y resultados por página

En **Evaluaciones**, el docente puede abrir **Plantilla en papel** para obtener una hoja A4 en blanco. En una evaluación guardada, **Hoja para imprimir** incluye materia, curso, instrucciones, duración, preguntas, imágenes y puntajes. La vista adapta el espacio de respuesta al tipo de pregunta y permite imprimir o guardar como PDF desde el navegador.

El catálogo admite búsqueda por título y estado. En **Resultados y revisión** se puede buscar por estudiante y estado del intento. Los filtros se aplican a las filas del listado. El promedio, las bandas de notas y la dificultad de las preguntas representan a todo el curso. Las exportaciones PDF y CSV incluyen la nómina completa.

## API principal

Prefijo `/api/evaluaciones`; todas las rutas requieren sesión y comprobación de recurso.

| Método y ruta | Función |
| --- | --- |
| POST `/` · GET `/asignacion/{id}` | Crear borrador / listar de una asignación autorizada. |
| GET `/asignacion/{id}/pagina` | Catálogo paginado por `q`, `estado`, `pagina` y `tamano` (8 por defecto, máximo 50). |
| GET `/plantilla.html`, `/{id}/plantilla.html` | Hoja A4 en blanco o de una evaluación, renderizada en JSP con JSTL. |
| GET `/{id}/plantilla/imagenes/{archivo}` | Imagen privada de esa pregunta para la vista de impresión docente. |
| GET `/{id}/resultados/pagina` | Filas paginadas por `q` y `estado`, con totales globales y estadísticas por pregunta. `pagina` empieza en 0 y `tamano` admite de 1 a 100 (20 por defecto). |
| GET, PUT `/{id}` | Consultar autor / guardar con `revision`. |
| POST `/{id}/publicar`, `/{id}/duplicar` | Publicar o crear copia. |
| GET `/estudiante/{id}` | Resumen propio o de representado. |
| POST `/{id}/intentos` | Iniciar/recuperar con `{solicitud: UUID}`. |
| GET `/intentos/{id}` | Recuperar con DTO seguro para alumno. |
| PUT `/intentos/{id}/respuestas` | `{revision,respuestas:{idPregunta:[valores]}}`. |
| POST `/intentos/{id}/entregar` | Entrega idempotente con lock y refresco. |
| POST `/{id}/finalizar` | Renunciar a intentos restantes y consolidar cuando corresponda. |
| GET, POST `/intentos/{id}/revision` | Revisión docente; POST `{puntos:{idPregunta:valor},observacion}`. |
| GET `/{id}/resultados[.csv\|.pdf]` | Estadísticas y exportación autorizada. |
| POST `/{id}/resultados/publicar` | Autorizar publicación manual. |
| GET `/operacion` | SUPER_ADMIN: fallos de cierre y reintentos pendientes. |
| POST `/operacion/{tipo}/{id}/reintentar` | SUPER_ADMIN: reabrir un trabajo fallido. |

Las rutas exactas de imágenes/archivos están en `EvaluationController`; las descargas devuelven enlaces privados de corta duración y headers seguros. Nunca usar un archivo como recurso público.

V43 crea definición, participantes, intentos, archivos y auditoría mínima. V46 persiste fallos de cierre y recordatorios. El cierre se revisa cada 15 segundos; hay hasta cinco reintentos con espera creciente. Los recordatorios de apertura/cierre se deduplican por evaluación, destinatario y tipo, y se cancelan cuando dejan de corresponder. El sistema no depende del navegador para terminar un intento vencido.
