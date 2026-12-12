# SAGAB — Manual de usuario

**Edición para usuarios finales · SAGAB · agosto de 2026**

Este manual enseña a utilizar SAGAB sin conocimientos técnicos. Está dirigido a Secretaría, Superadministración, docentes, DECE, Auditoría, representantes y estudiantes. Las opciones visibles cambian según el rol: si una pantalla no aparece, normalmente significa que esa cuenta no tiene permiso para usarla.

> [!IMPORTANT] SAGAB contiene información de estudiantes y menores de edad. No comparta contraseñas, cédulas, informes, comprobantes, capturas ni enlaces de descarga por canales no autorizados.

## Cómo utilizar este manual

Puede leerlo de principio a fin o ir directamente al módulo que necesita. En cada procedimiento encontrará:

- **Antes de empezar:** datos o permisos necesarios.
- **Pasos:** qué debe pulsar y en qué orden.
- **Resultado esperado:** qué debe aparecer si todo salió bien.
- **Si algo falla:** comprobaciones seguras antes de repetir.

Los nombres escritos en **negrita** representan botones, pestañas o campos reales de SAGAB. Cuando el manual diga “espere la confirmación”, no cierre la página ni repita la operación hasta ver un mensaje de éxito o error.

### Mapa rápido por perfil

| Si usted es… | Empiece por… | Menús habituales |
| --- | --- | --- |
| Secretaría / ADMIN | Secciones 7, 8, 9 y 15 | Inicio, Personal, Matrícula, Financiero, Mensajes, Calendario, Estudiantes matriculados |
| SUPER_ADMIN | Sección 8 y Gestión de cuentas | Funciones administrativas, Académico, Asistencia y Gestión de cuentas |
| Docente | Secciones 7, 13 y 14 | Inicio, Asistencia, Deberes, Recursos, Académico, Calendario |
| DECE | Secciones 14 y 18 | Estudiantes en seguimiento, Alertas de Asistencia, Calendario |
| Auditor | Sección 18 | Inicio y Auditoría |
| Representante | Secciones 13 a 17 | Portal Familiar: Resumen, Notas, Asistencia, Deberes, Pagos y mensajes |
| Estudiante | Secciones 13 a 17 | Portal Familiar con información propia |

### Cómo reconocer el estado de una pantalla

| Señal visual | Qué significa | Qué hacer |
| --- | --- | --- |
| Indicador girando o texto “Cargando” | SAGAB está consultando información | Espere; no pulse varias veces |
| Mensaje verde | La operación terminó correctamente | Lea la confirmación y compruebe el resultado |
| Mensaje amarillo | Falta atención o existe una condición pendiente | Revise los datos antes de continuar |
| Mensaje rojo | La operación no se guardó o requiere corrección | Lea el mensaje, corrija y vuelva a intentar una vez |
| Pantalla vacía con explicación | No hay datos para esos filtros | Cambie período, parcial, clase, fecha o búsqueda |
| Botón deshabilitado | Falta un dato o la acción no está permitida | Complete campos o consulte a la persona responsable |

---

## 1. ¿Qué es SAGAB?

SAGAB significa **Sistema Avanzado de Gestión Académica Bellini**. Es una aplicación web que concentra en un solo lugar los procesos académicos y administrativos de la institución.

SAGAB relaciona la información: una matrícula incorpora al estudiante en un paralelo; una asignación permite que un docente vea esa clase; una tarea revisada actualiza el libro académico; una ausencia puede generar una alerta DECE; y una obligación financiera aparece en el portal familiar correspondiente.

No es necesario instalar una aplicación en el computador o celular. Se utiliza desde un navegador mediante la dirección entregada por la institución.

## 2. ¿Para qué sirve?

SAGAB permite:

- Iniciar sesión con permisos de acuerdo con el trabajo de cada persona.
- Registrar personal, asignaciones y matrículas.
- Consultar estudiantes y generar fichas de matrícula.
- Publicar deberes y recursos académicos.
- Recibir y revisar entregas.
- Consultar calificaciones y generar papeletas.
- Registrar y consultar asistencia.
- Administrar calendario y comunicaciones institucionales.
- Registrar obligaciones y revisar comprobantes de pago.
- Dar seguimiento DECE.
- Consultar notificaciones y mensajes.
- Revisar la trazabilidad de operaciones sensibles.

La finalidad es reducir duplicación, mantener reglas uniformes y hacer que cada persona consulte únicamente la información que le corresponde.

## 3. Requisitos para utilizarlo

### Lo que necesita el usuario

1. Un navegador actualizado: Chrome/Chromium, Edge o Firefox reciente.
2. La dirección oficial de SAGAB proporcionada por la institución.
3. Un usuario y su contraseña, o el enlace de activación recibido para el primer acceso.
4. Acceso al correo de recuperación registrado en la cuenta.
5. Conexión estable a la red o Internet, según el despliegue institucional.
6. Para adjuntos: el archivo correcto, legible y dentro del tamaño permitido.

### Antes del primer acceso

- Confirme que la fecha y hora del equipo sean correctas.
- No use el modo privado si necesita mantener la sesión mientras completa un formulario largo.
- Tenga preparados los datos/documentos del trámite.
- En un equipo compartido, utilice un perfil separado del navegador y cierre sesión al terminar.

> [!TIP] Si trabaja desde un celular, colóquelo en posición vertical para formularios y horizontal para tablas anchas. El botón de menú aparece en la parte superior.

### Lo que no necesita

- No necesita instalar PostgreSQL, Java o Docker: eso corresponde al equipo técnico.
- No necesita enviar su contraseña a soporte.
- No necesita abrir directamente el backend ni la base de datos.

## 4. Cómo iniciar el sistema

### Como usuario final

1. Abra el navegador.
2. Escriba la dirección oficial completa de SAGAB.
3. Compruebe que la página muestre el nombre **SAGAB** y el formulario **Iniciar sesión**.
4. Si la dirección institucional usa HTTPS, compruebe el candado del navegador.
5. Continúe con la sección 5.

En una instalación local de desarrollo, la dirección verificada es `http://localhost:8088`. Esta dirección solo funciona en el equipo donde SAGAB está ejecutándose.

**Resultado esperado:** aparece una pantalla azul/aqua con los campos **Usuario** y **Contraseña**.

**Si no abre:** compruebe que escribió la dirección sin espacios, pruebe actualizar una vez y comuníquese con soporte. No cambie puertos ni desactive protecciones del navegador.

### Para el responsable de operación

El arranque técnico está explicado en `docs/como-ejecutar-sagab.md`. El usuario final no debe ejecutar comandos del servidor.

## 5. Inicio de sesión

### Entrar con una cuenta activa

**Antes de empezar:** tenga su usuario y contraseña. El usuario puede ser distinto del correo electrónico.

1. Pulse el campo **Usuario**.
2. Escriba el usuario exactamente como fue entregado, sin espacios al principio o al final.
3. Pulse **Contraseña** y escriba la clave respetando mayúsculas, minúsculas y símbolos.
4. Puede usar el icono de ojo para revisar temporalmente lo escrito. Ocúltelo antes de continuar si hay otras personas cerca.
5. Pulse **Ingresar al sistema** una sola vez.
6. Espere a que aparezca el inicio de su perfil.

**Resultado esperado:** SAGAB muestra su nombre, rol y los módulos permitidos.

### Primer ingreso: activar la cuenta

SAGAB no crea contraseñas a partir de la cédula ni entrega claves temporales. Cuando se crea una cuenta, envía un enlace de activación al correo de recuperación registrado.

1. Abra únicamente el mensaje enviado por la institución.
2. Compruebe que el enlace pertenece al dominio oficial de SAGAB.
3. Pulse **Activar cuenta**. El enlace abre la pantalla **Activar cuenta** y se oculta de la barra del navegador.
4. Escriba una contraseña de 8 a 64 caracteres, única y que no use en otros servicios. Aunque 8 es el mínimo, una frase más larga es más segura y fácil de recordar.
5. Repita exactamente la contraseña.
6. Pulse **Guardar contraseña** una sola vez.
7. Cuando aparezca **Contraseña guardada**, pulse **Ir al ingreso** e inicie sesión.

El enlace es personal, vence y solo funciona una vez. No use cédula, fecha de nacimiento, nombre, curso, teléfono, usuario, correo ni contraseñas anteriores. Si el enlace no llegó, venció o ya fue utilizado, solicite uno nuevo a la persona administradora.

### Mensajes posibles

| Mensaje | Significado | Acción segura |
| --- | --- | --- |
| Credenciales inválidas | Usuario, contraseña, estado o bloqueo no permiten el acceso | Revise una vez; no pruebe combinaciones repetidamente |
| Cuenta temporalmente bloqueada | Hubo cinco intentos fallidos | Espere 15 minutos y contacte a administración si continúa |
| Cuenta pendiente de activación | Todavía no se ha creado una contraseña segura | Use el enlace de activación recibido por correo |
| Enlace inválido o vencido | El enlace está incompleto, expiró o ya fue utilizado | Solicite un enlace nuevo; no reenvíe el anterior |
| Sesión expirada | La sesión terminó o fue revocada | Inicie sesión nuevamente |

> [!IMPORTANT] Por seguridad, SAGAB no confirma si un usuario existe o está inactivo. El mensaje genérico evita que terceros descubran cuentas válidas.

## 6. Recuperación de acceso

SAGAB ofrece una recuperación pública que siempre responde de la misma manera, exista o no la cuenta. Esto protege la privacidad y evita que otra persona averigüe qué usuarios están registrados.

### Si olvidó la contraseña

1. En la pantalla de ingreso, pulse **¿Olvidó su contraseña?**.
2. Escriba su usuario o correo electrónico.
3. Pulse **Enviar enlace** una sola vez.
4. SAGAB mostrará **Solicitud recibida**. Por seguridad, el mensaje no confirma si la cuenta existe.
5. Revise la bandeja de entrada y el correo no deseado del correo de recuperación registrado.
6. Abra el enlace oficial y escriba una contraseña nueva de 8 a 64 caracteres.
7. Repita la contraseña y pulse **Guardar contraseña**.
8. Cuando aparezca la confirmación, vuelva al ingreso.

El enlace de recuperación vence aproximadamente en 30 minutos y solo funciona una vez. Al completarlo, SAGAB cierra las demás sesiones. La persona administradora no puede ver la contraseña guardada.

Si no llega el mensaje, espere unos minutos y repita una sola vez. Después contacte a Secretaría/Superadministración por el canal institucional; no envíe contraseñas ni el enlace recibido.

### Si usted es SUPER_ADMIN

Use **Gestión de cuentas → Recuperación de acceso**:

1. Busque por nombre, usuario, correo o cédula.
2. Compruebe nombre completo, rol, usuario y estado.
3. Seleccione la cuenta correcta.
4. Pulse **Restablecer contraseña**.
5. Lea el resumen del diálogo: SAGAB enviará un enlace seguro y no mostrará una clave temporal.
6. Confirme solo si la identidad fue validada por el canal institucional.
7. Indique a la persona que revise su correo; nunca le pida que reenvíe el enlace.

No puede restablecer su propia cuenta ni otra cuenta `SUPER_ADMIN`. Esta limitación evita suplantaciones administrativas.

## 7. Dashboard

El dashboard es la primera pantalla de trabajo. Su contenido depende del perfil.

### Secretaría y administración

Puede mostrar estudiantes matriculados, comprobantes por revisar, valores pendientes, matrículas recientes, próximos eventos y mensajes recientes.

1. Revise el año lectivo indicado en el encabezado.
2. Lea los indicadores; un valor cero puede significar que no hay registros.
3. Pulse una tarjeta para abrir el detalle cuando esté habilitada.
4. Use los enlaces **Ver matriculados**, **Abrir calendario** o **Abrir mensajes**.
5. Al terminar una gestión, vuelva a **Inicio** para comprobar que el indicador cambió.

### Docente

La zona **Mis clases** define el contexto usado en los demás módulos.

1. Busque una materia o curso.
2. Pulse la tarjeta de la clase que va a trabajar.
3. Compruebe el indicador verde de **Clase activa**.
4. Abra Asistencia, Deberes, Recursos o Académico.
5. Antes de guardar, vuelva a comprobar materia, nivel y paralelo.

> [!TIP] Si el docente tiene varias clases, seleccionar primero la clase activa reduce errores de paralelo.

### Auditor

El inicio ofrece una referencia general; use **Auditoría** para la consulta detallada. El auditor no debe modificar información operativa.

### Si un dato parece incorrecto

- Confirme período, fecha, parcial y clase activa.
- Actualice una vez.
- Compruebe si la operación anterior mostró éxito.
- Reporte el indicador, filtro y hora; no envíe capturas con datos innecesarios.

## 8. Administración

### Orden recomendado para preparar un período

1. Confirmar período académico y catálogo de materias/cursos.
2. Registrar personal y cuentas docentes.
3. Crear asignaciones docente–materia–paralelo–período.
4. Registrar matrículas.
5. Configurar calendario y comunicaciones.
6. Crear obligaciones o rubros financieros aplicables.
7. Verificar el acceso con cada rol.

No altere ese orden sin revisar dependencias: un docente sin asignación no verá clases, y una matrícula sin paralelo no puede alimentar asistencia.

### Gestión de cuentas — SUPER_ADMIN

La pantalla tiene secciones de recuperación y listado de cuentas.

**Buscar y filtrar**

1. Abra **Gestión de cuentas**.
2. Escriba nombre, usuario, correo o cédula.
3. Si usa el listado, filtre también por rol o estado.
4. Espere a que termine la búsqueda.
5. Compruebe la identidad antes de seleccionar una acción.

**Habilitar o deshabilitar**

1. Seleccione la cuenta.
2. Pulse la acción de estado.
3. Lea las consecuencias: deshabilitar impide el acceso y revoca sesiones.
4. Confirme.
5. Busque nuevamente y compruebe el nuevo estado.

**Eliminar una cuenta**

La eliminación es lógica y está restringida. No se puede eliminar la cuenta propia ni otra cuenta `SUPER_ADMIN`. Confirme que la persona ya no necesita acceso y que existe respaldo/procedimiento institucional.

## 9. Estudiantes

### Registrar una matrícula

**Quién:** ADMIN o SUPER_ADMIN.  
**Antes de empezar:** datos personales, paralelo/período, contactos, representante e información de salud autorizada.

1. Abra **Matrícula**.
2. En **Datos del estudiante**, escriba nombres, apellidos y cédula ecuatoriana de 10 dígitos.
3. Seleccione fecha de nacimiento y género.
4. Seleccione **Período y paralelo a matricular**. Si no carga, use **Reintentar** una vez.
5. Complete dirección y teléfono opcional.
6. En **Información de salud**, registre únicamente datos necesarios y autorizados.
7. Complete nombres, apellidos, cédula, parentesco, teléfono y correo del representante.
8. Revise cada bloque desde el principio.
9. Pulse el botón de registro una sola vez.
10. Espere el mensaje con el código de matrícula y el usuario creado.
11. En una instalación de demostración, pulse **Copiar enlace de activación** y entréguelo únicamente al estudiante o a su representante. Cuando el correo institucional está configurado, SAGAB envía al correo registrado el código `EST-…`, el usuario del estudiante y ese enlace de activación.
12. La persona abre el enlace y establece una contraseña propia de 8 a 64 caracteres. El enlace vence y solo funciona una vez.

**Resultado esperado:** matrícula activa, estudiante en la nómina, cuenta de estudiante creada y ficha PDF disponible. La cuenta queda inactiva hasta completar el enlace seguro; después podrá iniciar sesión con la contraseña elegida.

La cédula sirve para identificar a la persona, pero **no es una contraseña**. SAGAB nunca debe enviarla ni guardarla como clave de acceso.

**Errores frecuentes:** cédula inválida/duplicada, fecha de nacimiento futura, teléfono incompleto, correo inválido o paralelo inexistente.

### Matricular varios estudiantes con un CSV

1. Abra **Matrícula**; el panel **Matrícula masiva (CSV)** está al inicio.
2. Descargue el CSV de ejemplo y reemplace sus filas, sin cambiar la cabecera. Use hasta 100 estudiantes.
3. En una hoja de cálculo, trate las cédulas y teléfonos como **texto** para no perder el cero inicial, escriba las fechas como `AAAA-MM-DD` y guarde como **CSV UTF-8**.
4. Confirme en la columna `documentos` que se entregaron los cuatro requisitos.
5. Seleccione el archivo y pulse **Importar matrículas**.

**Resultado esperado:** lista de códigos y usuarios creados. Si aparece un error, indica la fila; no se guardó ninguna matrícula, así que corrija el archivo y vuelva a subirlo.

### Consultar estudiantes matriculados

1. Abra **Estudiantes matriculados**.
2. Confirme el período/listado mostrado.
3. Busque por nombre, cédula, código, curso o representante. Use **Siguiente** y **Anterior** para recorrer las coincidencias.
4. Pulse **Ver datos** en la fila del estudiante.
5. Use la acción PDF para descargar la ficha de matrícula.
6. Abra el PDF y compruebe identidad y período antes de enviarlo o imprimirlo.

No distribuya fichas por chats personales ni las deje abiertas en equipos compartidos.

### Editar una ficha o retirar una matrícula

Desde **Ver datos**, pulse **Editar ficha** para corregir dirección, contacto de emergencia, teléfono del estudiante, institución de procedencia o información de salud. Pulse **Guardar cambios** y revise la ficha actualizada.

Para dar de baja al estudiante, elija **Retirar matrícula**, compruebe el nombre y pulse **Confirmar retiro**. El estudiante sale de la nómina activa y se desactiva su acceso estudiantil. Secretaría conserva su historial académico y financiero.

## 10. Profesores

### Crear una cuenta de personal

1. Abra **Personal**.
2. Complete nombres, apellidos, cédula, teléfono y correo institucional.
3. Seleccione el rol correcto: Secretaría o Docente según corresponda.
4. Para docente, complete título u otros datos solicitados.
5. Revise que correo y cédula pertenezcan a la misma persona.
6. Guarde una sola vez.
7. Compruebe el mensaje **Cuenta creada correctamente**.

### Asignar materias al docente

Crear la persona no asigna automáticamente una clase.

1. En **Personal**, vaya a **Asignación de materias**.
2. Seleccione docente.
3. Seleccione una o varias materias.
4. Seleccione paralelo y período.
5. Guarde.
6. Busque la asignación en la tabla inferior.
7. Compruebe docente, materia, curso/paralelo y período.

**Resultado esperado:** el docente ve la clase en **Inicio → Mis clases**.

**Si falla:** revise duplicados y relaciones académicas. No elimine una asignación que ya tenga notas, asistencia o tareas relacionadas.

## 11. Cursos

El curso es el nivel académico definido por el catálogo institucional. No es un campo de texto libre para usuarios normales.

Antes de matricular o asignar materias:

1. Compruebe que el nivel exista en el catálogo.
2. Confirme que corresponde al año lectivo.
3. Seleccione el curso desde la lista; no intente escribir uno diferente.
4. Si falta, solicite a la persona administradora/técnica que revise el catálogo.

Modificar un catálogo utilizado puede cambiar filtros y reportes; no lo haga como solución rápida a un error de selección.

## 12. Paralelos

Un paralelo combina nivel, sección y año lectivo. Es la frontera principal para nómina, asistencia, materias y acceso docente.

### Comprobación antes de trabajar

1. Lea nivel y sección completos.
2. Confirme período/año lectivo.
3. Para docentes, confirme la clase activa.
4. Compruebe el número de estudiantes esperado.
5. Si falta alguien, no lo agregue desde una pantalla académica: solicite revisar su matrícula.

Un docente solo puede consultar estudiantes de paralelos donde tenga una asignación real.

## 13. Calificaciones

### Preparar una prueba en papel

1. Abra **Evaluaciones** con una cuenta docente y seleccione la materia y el curso.
2. Para escribir las preguntas a mano, pulse **Plantilla en papel**. Para utilizar preguntas ya guardadas, localice la evaluación por título o estado y pulse **Hoja para imprimir**.
3. Revise las instrucciones, los puntajes y los espacios de respuesta. Pulse **Imprimir** y elija una impresora o **Guardar como PDF** en el navegador.

### Docente — consultar el libro académico

1. En **Inicio**, seleccione la clase.
2. Abra **Académico**.
3. Seleccione el parcial 1, 2 o 3.
4. Revise las actividades publicadas y entregas calificadas.
5. Abra el detalle cuando necesite comprobar una nota.
6. Confirme que el promedio corresponde al parcial visible.

Las notas operativas provienen de entregas revisadas; el ingreso manual histórico está deshabilitado.

### Docente — calificar una entrega

1. Abra **Deberes** y confirme clase/parcial.
2. Seleccione la tarea.
3. Abra la entrega pendiente del estudiante correcto.
4. Descargue y revise el archivo.
5. Escriba una observación respetuosa y suficiente.
6. Ingrese una nota entre 1 y 10.
7. Confirme la revisión.
8. Espere el mensaje de éxito.
9. Compruebe que la entrega aparece **Revisada** y que el libro se actualizó.

No abra dos ventanas para calificar la misma entrega. SAGAB protege la fila contra revisiones simultáneas, pero el procedimiento correcto sigue siendo trabajar en una sola sesión.

### Solicitar un cambio de nota

1. Localice la entrega ya revisada.
2. Pulse la acción para solicitar cambio.
3. Escriba la nueva nota y un motivo verificable.
4. Revise estudiante, actividad, nota actual y propuesta.
5. Envíe la solicitud.
6. Espere la resolución de Secretaría.

La nota no cambia hasta que ADMIN/SUPER_ADMIN aprueba la solicitud.

### Secretaría — resolver un cambio

1. Abra la sección de solicitudes académicas.
2. Filtre solicitudes pendientes.
3. Compruebe estudiante, docente, actividad, nota actual, nueva y motivo.
4. Elija **Aprobar** o **Rechazar**.
5. Escriba la observación de resolución si se solicita.
6. Confirme.
7. Compruebe el nuevo estado y, si aprobó, la actualización del libro.

### Secretaría — generar una papeleta

1. Abra la consulta académica.
2. Busque y seleccione al estudiante correcto.
3. Confirme período/parcial.
4. Pulse **Generar papeleta**.
5. Espere la descarga PDF.
6. Abra el documento y revise identidad, materias y notas.

### Representante o estudiante

1. Abra **Portal Familiar → Notas**.
2. Si es representante, seleccione al estudiante.
3. Seleccione parcial 1, 2 o 3.
4. Pulse una materia para desplegar actividades.
5. Revise notas y promedio; no confunda “sin calificar” con cero.

## 14. Asistencia

### Docente — registrar asistencia diaria

**Antes:** seleccione la clase correcta y confirme la fecha.

1. Abra **Asistencia**.
2. Seleccione paralelo y fecha; no se permiten fechas futuras.
3. Espere la nómina completa.
4. Para cada estudiante marque presente, atraso o ausencia según las opciones mostradas.
5. Cuando corresponda, diferencie ausencia justificada e injustificada y añada el motivo requerido.
6. Revise que ningún estudiante aparezca dos veces.
7. Compruebe el resumen de marcas.
8. Pulse **Guardar asistencia** una sola vez.
9. Espere la confirmación.

**Resultado:** registro diario actualizado. Tres o más ausencias injustificadas consecutivas pueden crear una alerta para DECE.

### Corregir una marca

Vuelva al mismo paralelo y fecha, cambie únicamente la marca necesaria, revise y guarde. No cambie la fecha para “compensar” un error.

### DECE — revisar alertas

1. Abra **Alertas de Asistencia**.
2. Seleccione el paralelo.
3. Revise estudiantes con ausencias injustificadas consecutivas.
4. Abra el contexto del estudiante cuando corresponda.
5. Inicie o actualice un seguimiento siguiendo el protocolo institucional.

### Familia — consultar

Abra **Portal Familiar → Asistencia**. Revise fecha, estado y justificación. Si detecta un error, contacte a la institución; la familia no edita el registro.

## 15. Mora y pagos

### Secretaría — consultar estado financiero

1. Abra **Financiero**.
2. Busque al estudiante y confirme identidad.
3. Revise obligaciones, valores, fechas y estados.
4. Abra el detalle antes de cambiar un comprobante.
5. Compruebe referencia, banco/titular, valor y archivo.
6. Apruebe, rechace o anule según el procedimiento institucional.
7. Espere el mensaje de éxito y actualice el listado.

Nunca apruebe solo porque existe un archivo: confronte el pago con la evidencia bancaria autorizada.

### Representante — subir un comprobante

1. Abra **Portal Familiar → Pagos**.
2. Seleccione al estudiante si tiene más de uno.
3. Identifique la obligación o tipo de pago correcto.
4. Complete fecha, valor, referencia, banco/titular y asunto.
5. Adjunte una imagen o PDF legible.
6. Revise toda la información.
7. Pulse **Enviar comprobante** una vez.
8. Espere la confirmación.

**Resultado esperado:** estado pendiente de revisión. Enviar un comprobante no significa que fue aprobado.

**Si la página parece lenta:** actualice el listado antes de volver a enviar; evite duplicados.

## 16. Notificaciones

### Portal Familiar

1. Abra **Resumen** o la zona de notificaciones.
2. Identifique los elementos no leídos.
3. Pulse una notificación para leerla completa.
4. SAGAB la marca como leída; esto no la elimina.
5. Use el enlace/módulo relacionado si la notificación requiere una acción.

### Mensajes institucionales — Secretaría

1. Abra **Mensajes institucionales**.
2. Elija el tipo y los destinatarios autorizados.
3. Escriba un asunto claro.
4. Redacte el mensaje sin incluir secretos ni datos excesivos.
5. Revise destinatarios y contenido.
6. Envíe una sola vez.
7. Compruebe la confirmación y el historial.

Las notificaciones internas funcionan aunque el correo SMTP no esté configurado. No dé por hecho que cada notificación también llega por correo.

## 17. Reportes

SAGAB puede generar fichas de matrícula, papeletas y documentos/listados desde diferentes módulos.

### Procedimiento seguro para cualquier reporte

1. Abra el módulo de origen.
2. Aplique período, estudiante, parcial, paralelo o fecha.
3. Compruebe el resumen visible.
4. Pulse la acción PDF/descarga una sola vez.
5. Espere a que el navegador termine.
6. Abra el archivo descargado.
7. Revise nombre, código, período y datos principales.
8. Guarde o distribuya solo en el repositorio/canal institucional.

Si el navegador bloquea la descarga, autorícela únicamente para el dominio oficial de SAGAB.

## 18. Auditoría

### AUDITOR, ADMIN y SUPER_ADMIN

La auditoría es de consulta; no permite editar registros.

1. Abra **Auditoría**.
2. Elija una pestaña: cambios, eventos de seguridad o historial por fila.
3. Para cambios, filtre por tabla y usuario cuando sea necesario.
4. Para historial, escriba la tabla y el identificador exactos.
5. Revise operación, fecha, responsable y valores disponibles.
6. Cambie de página para continuar; los parámetros tienen límites.
7. Documente la referencia necesaria sin copiar datos personales innecesarios.

### DECE — seguimiento de estudiantes

1. Abra **Estudiantes en seguimiento**.
2. Busque al estudiante correcto.
3. Revise promedio, calificaciones y ausencias mostradas.
4. Cree o actualice fecha, estado y observación.
5. Guarde y compruebe el historial.
6. Use **Mensajes** solo cuando exista cuenta/correo activo y el contenido sea apropiado.

La información DECE requiere confidencialidad reforzada. No se debe copiar a documentos personales.

## 19. Configuración

### Configuración funcional visible

Dependiendo del rol, SAGAB permite trabajar con períodos, materias, paralelos, asignaciones, calendario y mensajes. Estos datos influyen en varios módulos.

Antes de modificar una configuración funcional:

1. Compruebe si ya tiene datos relacionados.
2. Confirme período y alcance.
3. Evite renombrar para corregir un error que en realidad pertenece a una matrícula/asignación.
4. Guarde y verifique el módulo consumidor.

### Configuración técnica no visible

Contraseñas del servidor, JWT, correo, almacenamiento, dominios, copias de seguridad y Cloudflare corresponden al personal técnico. Nunca deben pegarse en campos normales de SAGAB.

## 20. Roles y permisos

| Rol | Puede trabajar principalmente con | No debe esperar ver |
| --- | --- | --- |
| SUPER_ADMIN | Gestión de cuentas y operación administrativa ampliada | Acciones contra sí mismo u otro SUPER_ADMIN |
| ADMIN | Personal, matrícula, finanzas, mensajes, calendario y nómina | Gestión exclusiva de cuentas SUPER_ADMIN |
| DOCENTE | Sus clases, asistencia, deberes, recursos, académico y calendario | Matrículas, finanzas o estudiantes fuera de sus paralelos |
| DECE | Seguimientos, alertas y calendario | Finanzas, gestión de cuentas o libro global |
| AUDITOR | Dashboard y bitácora de solo lectura | Edición de operaciones auditadas |
| REPRESENTANTE | Estudiantes vinculados, notas, asistencia, deberes y pagos | Información de otras familias |
| ESTUDIANTE | Información académica propia | Información de otros estudiantes |

### Regla importante

El menú solo ayuda a navegar. La API vuelve a comprobar rol y propiedad en cada operación. Cambiar una URL manualmente no concede acceso.

### Si falta un módulo que debería tener

1. Confirme que inició con la cuenta correcta.
2. Cierre sesión y vuelva a entrar una vez.
3. Compruebe con Secretaría el rol de la cuenta.
4. Para docentes, compruebe la asignación de materia/paralelo/período.
5. No solicite que “habiliten todo”; pida únicamente el permiso necesario.

## 21. Errores comunes

| Mensaje o síntoma | Causa probable | Qué debe hacer |
| --- | --- | --- |
| Credenciales inválidas | Usuario, clave, estado o bloqueo | Revise escritura; espere si hubo varios intentos; contacte a administración |
| Sesión expirada | Pasaron aproximadamente 15 minutos o la cuenta cambió | Inicie sesión otra vez; no repita la operación sin comprobar si se guardó |
| No autorizado / acceso denegado | El rol o la propiedad no permiten la acción | Vuelva a su módulo y reporte si la asignación debería existir |
| No hay asignaciones | El docente no está relacionado con materia/paralelo/período | Solicite a Secretaría crear/corregir la asignación |
| No hay estudiantes | Filtro equivocado o matrículas faltantes | Revise período, paralelo y nómina |
| Archivo rechazado | Tipo real, firma o tamaño no permitido | Use el archivo original permitido; no cambie solo su extensión |
| Fecha inválida | Fecha futura o fuera de la regla del módulo | Corrija fecha y reloj del equipo |
| Ya existe un registro | Se repitió matrícula, asistencia, entrega u operación | Actualice y confirme antes de intentar nuevamente |
| No aparece el promedio | Actividades sin revisar o parcial equivocado | Revise entregas, estados y parcial |
| Comprobante sigue pendiente | Todavía no fue revisado | Espere; no vuelva a subirlo |
| Descarga no inicia | Bloqueo del navegador o enlace temporal vencido | Genere de nuevo desde SAGAB y permita descargas del dominio oficial |
| Página no abre | Servicio/red detenidos | Compruebe conexión y comuníquese con soporte |

### Cómo reportar un problema útilmente

Incluya:

- Su rol, no su contraseña.
- Módulo y acción que intentaba realizar.
- Fecha/hora aproximada.
- Filtro, período, parcial o clase usados.
- Mensaje exacto mostrado.
- Si la operación llegó a mostrar éxito.

No incluya JWT, contraseñas, archivos médicos ni una captura completa si basta con el mensaje.

## 22. Preguntas frecuentes

**¿Por qué no veo lo mismo que otra persona?**  
Porque cada rol y relación de datos tiene permisos diferentes.

**¿Puedo cambiar directamente una nota ya registrada?**  
No. El docente envía una solicitud y Secretaría la aprueba o rechaza.

**¿Puedo editar un deber después de enviarlo?**  
No. La entrega definitiva se cierra para preservar la evidencia.

**¿Puedo enviar otra vez si la pantalla tardó?**  
Primero actualice y revise el estado. Repetir puede crear duplicados cuando el módulo lo permita.

**¿“Sin calificar” significa cero?**  
No. Significa que la actividad aún no tiene una calificación registrada.

**¿Un comprobante subido ya está pagado?**  
No. Debe ser revisado y aprobado.

**¿Un enlace de descarga es permanente?**  
No. Los enlaces son temporales; vuelva al módulo para generar uno nuevo.

**¿Puedo compartir mi usuario con un compañero?**  
No. Las acciones quedan asociadas a su cuenta.

**¿Puedo usar SAGAB desde el celular?**  
Sí, con un navegador actualizado y la URL oficial. Algunas tablas se leen mejor en horizontal.

**¿La campana siempre envía correo?**  
No. La notificación interna puede funcionar sin correo.

**¿Por qué se cerró mi sesión?**  
Puede haber expirado, cambiado la contraseña, deshabilitado la cuenta o incrementado su versión de seguridad.

**¿Puedo abrir SAGAB desde Internet?**  
Solo mediante la dirección autorizada por la institución. No use túneles o enlaces personales.

## 23. Cómo cerrar sesión

1. Termine o cancele cualquier formulario abierto.
2. Compruebe que la última operación importante mostró confirmación.
3. Pulse **Cerrar sesión** en la parte inferior del menú lateral o en el encabezado del Portal Familiar.
4. Confirme que volvió al formulario de acceso.
5. En un equipo compartido, cierre todas las pestañas y la ventana del navegador.

Cerrar únicamente la pestaña no siempre elimina inmediatamente la sesión guardada en ese perfil del navegador.

## 24. Buenas prácticas

### Todos los usuarios

- Use una contraseña larga, única y distinta de su cédula.
- Mantenga el navegador y el sistema actualizados.
- Lea estudiante, período, parcial, paralelo y fecha antes de guardar.
- Pulse cada acción una sola vez y espere la confirmación.
- Cierre sesión en equipos compartidos.
- Reporte accesos o cambios inesperados inmediatamente.

### Cuando maneje datos de estudiantes

- Consulte únicamente lo necesario para su función.
- No use cuentas de otra persona.
- No guarde PDFs en carpetas personales o públicas.
- No copie información médica/DECE a chats.
- Elimine de forma segura copias temporales según la política institucional.

### Antes de una operación importante

1. Cuenta y rol correctos.
2. Estudiante/docente correctos.
3. Período, parcial, fecha y paralelo correctos.
4. Archivo y valor correctos.
5. Conexión estable.
6. Confirmación posterior visible.

---

# Recorridos completos por rol

## Ruta diaria de Secretaría

1. Inicie sesión y confirme año lectivo.
2. Revise matrículas recientes, valores y comprobantes pendientes.
3. Atienda Personal/asignaciones antes de reportar clases faltantes.
4. Registre matrículas y compruebe la nómina.
5. Revise comprobantes con evidencia externa.
6. Consulte mensajes/calendario.
7. Resuelva solicitudes de cambio de nota.
8. Genere documentos solo con filtros verificados.
9. Cierre sesión.

## Ruta diaria del Docente

1. Inicie sesión.
2. En **Mis clases**, seleccione la clase activa.
3. Registre asistencia del día.
4. Revise entregas pendientes y califique en una sola ventana.
5. Publique deberes/recursos con parcial y fecha correctos.
6. Consulte el libro académico.
7. Revise calendario.
8. Cierre sesión.

## Ruta de DECE

1. Revise **Alertas de Asistencia** por paralelo.
2. Confirme el historial antes de crear un seguimiento.
3. Abra **Estudiantes en seguimiento**.
4. Registre una observación objetiva y el estado correcto.
5. Revise historial y mensajes.
6. Mantenga confidencialidad reforzada.
7. Cierre sesión.

## Ruta del Auditor

1. Inicie sesión con cuenta propia.
2. Defina qué operación, tabla, fila, usuario o período necesita comprobar.
3. Consulte cambios/eventos con filtros mínimos.
4. Correlacione fecha, responsable y operación.
5. Documente referencias, no copias completas de PII.
6. No intente editar datos auditados.
7. Cierre sesión.

## Ruta del Representante o Estudiante

1. Inicie sesión y, si es representante, seleccione al estudiante correcto.
2. Revise resumen y notificaciones.
3. Consulte notas por parcial y materia.
4. Consulte asistencia.
5. Revise deberes y entregue solo antes del plazo.
6. Consulte pagos y envíe comprobantes una sola vez.
7. Lea mensajes.
8. Cierre sesión, especialmente desde un celular compartido.

---

# Requerimientos funcionales reales

Los requerimientos funcionales describen acciones que SAGAB debe permitir. “Evidencia para el usuario” indica cómo comprobar que la función terminó.

## RF-001 — Autenticar una cuenta

**Actor:** cualquier cuenta activa.  
**Antes:** usuario existente y contraseña.  
**Pasos:** escribir credenciales, enviar, superar validación de estado/bloqueo y completar cambio obligatorio si aplica.  
**Resultado:** sesión de duración limitada con nombre y roles; el valor predeterminado es 15 minutos.  
**Reglas:** cinco intentos fallidos bloquean temporalmente; el error es genérico.  
**Evidencia:** aparece el inicio correspondiente al rol.

## RF-002 — Cambiar la contraseña propia

**Actor:** usuario autenticado.  
**Antes:** conocer la clave actual o usar el flujo obligatorio.  
**Pasos:** escribir actual, nueva y confirmación; enviar.  
**Resultado:** contraseña almacenada de forma segura y sesión renovada.  
**Reglas:** tokens anteriores quedan invalidados.  
**Evidencia:** confirmación y acceso continuado con la nueva sesión.

## RF-002A — Activar una cuenta y recuperar el acceso

**Actor:** persona invitada o usuaria que olvidó su contraseña.  
**Antes:** correo de recuperación válido y acceso al enlace oficial.  
**Pasos:** solicitar o recibir el enlace, abrirlo, crear una contraseña de 8 a 64 caracteres y confirmarla.  
**Resultado:** activación de la cuenta o reemplazo seguro de la contraseña; sesiones y enlaces anteriores revocados.  
**Reglas:** token aleatorio, almacenado solo como huella, de un solo uso y con vencimiento; la solicitud pública no revela si existe una cuenta.  
**Evidencia:** aparece **Contraseña guardada** y es posible iniciar sesión con la nueva clave.

## RF-003 — Gestionar cuentas

**Actor:** SUPER_ADMIN.  
**Pasos:** buscar, seleccionar, habilitar, deshabilitar, restablecer o eliminar lógicamente.  
**Resultado:** estado actualizado y sesiones revocadas cuando corresponde.  
**Reglas:** no actuar sobre sí mismo ni tomar/eliminar otra cuenta SUPER_ADMIN.  
**Evidencia:** nuevo estado en el listado y evento auditado.

## RF-004 — Registrar matrícula

**Actor:** ADMIN/SUPER_ADMIN.  
**Datos:** identidad, nacimiento, paralelo/período, contactos, representante y salud autorizada.  
**Resultado:** estudiante matriculado, código y cuenta cuando corresponde.  
**Reglas:** cédula/formato/duplicados/catálogos válidos.  
**Evidencia:** mensaje de éxito, aparición en nómina y ficha PDF.

## RF-005 — Consultar estudiantes matriculados

**Actor:** Secretaría/Superadministración.  
**Pasos:** abrir nómina, buscar, seleccionar y consultar detalle.  
**Resultado:** listado del período y PDF individual.  
**Reglas:** respetar período y privacidad.  
**Evidencia:** estudiante y datos coinciden con la matrícula.

## RF-006 — Gestionar personal y asignaciones

**Actor:** administración.  
**Pasos:** crear persona/cuenta; relacionar docente, materia, paralelo y período.  
**Resultado:** contexto de clase disponible.  
**Reglas:** evitar duplicados y eliminación con datos académicos.  
**Evidencia:** asignación en la tabla y clase visible al docente.

## RF-007 — Publicar tareas y adjuntos

**Actor:** docente dueño de la asignación.  
**Datos:** título, descripción, límite futuro, parcial, puntaje y adjuntos.  
**Resultado:** tarea visible y entregas pendientes para la nómina.  
**Reglas:** no mover de parcial ni eliminar cuando existe trabajo iniciado.  
**Evidencia:** tarea en la lista del docente y Portal Familiar.

## RF-008 — Enviar una entrega

**Actor:** estudiante o representante vinculado.  
**Antes:** plazo abierto y entrega pendiente.  
**Pasos:** elegir archivo permitido, revisar y confirmar entrega definitiva.  
**Resultado:** entrega cerrada y docente notificado.  
**Reglas:** una sola entrega, tipo/tamaño reales y fecha límite.  
**Evidencia:** estado enviado; no vuelva a adjuntar.

## RF-009 — Revisar una entrega

**Actor:** docente dueño.  
**Pasos:** abrir entrega, descargar, escribir observación, nota 1–10 y confirmar.  
**Resultado:** estado revisado, libro sincronizado y familia notificada.  
**Reglas:** revisión protegida contra concurrencia.  
**Evidencia:** nota visible en entrega y libro.

## RF-010 — Consultar libro y papeleta

**Actor:** docente autorizado, administración o familia propia según pantalla.  
**Pasos:** elegir estudiante/clase, período y parcial; consultar o generar PDF.  
**Resultado:** actividades, promedio y documento.  
**Reglas:** propiedad/asignación comprobadas por el servidor.  
**Evidencia:** identidad y parcial correctos en pantalla/PDF.

## RF-011 — Solicitar y resolver cambio de nota

**Actor:** docente solicita; ADMIN/SUPER_ADMIN resuelve.  
**Datos:** entrega, nota nueva, motivo y resolución.  
**Resultado:** aprobación actualiza entrega/libro; rechazo conserva nota.  
**Reglas:** una solicitud formal reemplaza la edición directa.  
**Evidencia:** estado final e historial.

## RF-012 — Registrar asistencia

**Actor:** docente o administración autorizada.  
**Datos:** paralelo, fecha y una marca por estudiante.  
**Resultado:** registro diario actualizado.  
**Reglas:** sin fechas futuras ni estudiantes ajenos/duplicados.  
**Evidencia:** confirmación y marcas al reabrir fecha.

## RF-013 — Consultar asistencia y alertas

**Actor:** docente, DECE, administración o familia propia.  
**Resultado:** nómina diaria, alertas o historial individual según rol.  
**Reglas:** tres ausencias injustificadas consecutivas pueden alertar a DECE.  
**Evidencia:** fechas/estados correctos y acceso limitado.

## RF-014 — Publicar recursos académicos

**Actor:** docente dueño.  
**Datos:** sílabo, formato, material semanal o enlace HTTP(S).  
**Resultado:** recurso disponible al paralelo.  
**Reglas:** archivos descargados de forma opaca; enlaces válidos.  
**Evidencia:** recurso aparece en la clase correcta.

## RF-015 — Gestionar calendario

**Actor:** administración gestiona; roles autorizados consultan.  
**Datos:** título, fechas, lugar, alcance y adjuntos.  
**Resultado:** evento publicado y posibles notificaciones.  
**Reglas:** fechas coherentes y audiencia autorizada.  
**Evidencia:** evento en calendario y dashboard aplicable.

## RF-016 — Mensajería institucional

**Actor:** administración/docente según tipo; destinatarios leen.  
**Datos:** asunto, cuerpo, destinatarios o paralelo.  
**Resultado:** mensaje en bandeja con estado de lectura.  
**Reglas:** límites y destinatarios autorizados.  
**Evidencia:** confirmación de envío e historial.

## RF-017 — Gestionar obligaciones y pagos

**Actor:** administración; familia consulta/carga comprobante.  
**Datos:** rubro, monto, referencia, fecha y evidencia.  
**Resultado:** estado de cuenta y revisión/aprobación/rechazo/anulación.  
**Reglas:** montos válidos y estudiante propio.  
**Evidencia:** estado actualizado sin duplicar el envío.

## RF-018 — Notificar eventos

**Actor:** el sistema.  
**Disparadores:** calificación, entrega, riesgo, calendario y otros eventos.  
**Resultado:** notificación personal no leída/leída.  
**Reglas:** destinatario determinado por relaciones reales.  
**Evidencia:** elemento visible en bandeja/resumen.

## RF-019 — Seguimiento DECE

**Actor:** DECE.  
**Pasos:** buscar, crear/editar seguimiento, consultar historial y enviar mensajes.  
**Resultado:** expediente de acompañamiento.  
**Reglas:** acceso confidencial limitado y observaciones responsables.  
**Evidencia:** estado/historial actualizados.

## RF-020 — Consultar auditoría

**Actor:** AUDITOR/ADMIN/SUPER_ADMIN.  
**Pasos:** filtrar cambios/eventos o consultar tabla/fila.  
**Resultado:** historial paginado de solo lectura.  
**Reglas:** parámetros acotados e información sensible parcialmente redactada.  
**Evidencia:** operación, fecha y contexto trazables.

## RF-021 — Dashboard y reportes

**Actor:** roles autorizados.  
**Resultado:** indicadores, detalles y PDFs según permisos.  
**Reglas:** filtros/período y propiedad de datos.  
**Evidencia:** indicadores coherentes y documentos revisables.

## RF-022 — Almacenar y descargar archivos

**Actor:** cualquier módulo autorizado.  
**Pasos:** validar tipo/tamaño, almacenar, generar enlace temporal y descargar.  
**Resultado:** archivo disponible sin ruta pública permanente.  
**Reglas:** no ejecutar uploads dentro del origen SAGAB.  
**Evidencia:** descarga como archivo y rechazo seguro de formatos inválidos.

---

# Requerimientos no funcionales para el usuario

Los requerimientos no funcionales describen cómo debe comportarse SAGAB. Algunos están implementados y otros requieren medidas institucionales adicionales.

| ID | Tema | Qué debe experimentar el usuario | Estado verificado |
| --- | --- | --- | --- |
| RNF-001 | Seguridad de contraseñas | La contraseña no se muestra ni se recupera en texto; no se deriva de la cédula ni se entrega como clave temporal | Implementado |
| RNF-002 | Sesiones | La sesión expira y se invalida al cambiar estado/contraseña | Implementado |
| RNF-003 | Autorización | Cada rol y propietario ve únicamente recursos permitidos | Implementado y probado |
| RNF-004 | Privacidad | Datos académicos, familiares, financieros y DECE requieren uso mínimo y controlado | Parcial: depende también de la política institucional |
| RNF-005 | Integridad | Notas, asistencia y pagos tienen validaciones y trazabilidad | Implementado; requiere procedimientos humanos correctos |
| RNF-006 | Auditoría | Cambios sensibles y eventos pueden consultarse sin edición desde la app | Implementado |
| RNF-007 | Archivos | Tipos/tamaños se validan y las descargas no ejecutan contenido activo | Implementado y probado |
| RNF-008 | Usabilidad | Estados de carga, error, vacío y confirmación orientan la operación | Implementado en módulos principales |
| RNF-009 | Accesibilidad | Navegación por teclado, etiquetas y diseño adaptable deben permitir uso amplio | Parcial; falta auditoría formal WCAG/axe |
| RNF-010 | Rendimiento | Listas usan filtros/paginación y módulos grandes cargan de forma diferida | Implementado parcialmente; falta prueba con volumen institucional |
| RNF-011 | Compatibilidad | Debe funcionar en navegadores modernos y celular | Implementado; validar dispositivos institucionales |
| RNF-012 | Disponibilidad | El usuario debe acceder por la URL institucional durante el horario definido | Depende de servidor, red, monitoreo y soporte |
| RNF-013 | Recuperación | La institución debe poder restaurar datos después de una falla | Automatización y ensayo aislado DB + storage aprobados; falta el simulacro con proveedor, PITR y RPO/RTO institucionales |
| RNF-014 | Comunicación segura | Producción debe usar HTTPS/túnel administrado y controles de acceso | Requerido antes de publicación pública |
| RNF-015 | Mantenibilidad | Cambios deben probarse, documentarse y respetar migraciones | Reglas y documentación implementadas |
| RNF-016 | Protección contra abuso | Intentos de login/recuperación tienen límites por instancia; producción añade límites en el borde | Implementado con defensa en profundidad; validar capacidad institucional |
| RNF-017 | Claridad de errores | El usuario recibe mensajes útiles sin detalles internos o secretos | Implementado |
| RNF-018 | Consistencia temporal | Fechas se validan y el servidor usa la zona institucional | Implementado; el reloj del dispositivo debe ser correcto |

## Qué significan estos estados

- **Implementado:** existe en el sistema y fue comprobado en la auditoría.
- **Parcial:** SAGAB aporta una parte, pero requiere pruebas, configuración o normas adicionales.
- **Pendiente/Requerido:** no debe darse por resuelto; corresponde al equipo responsable antes de producción.

---

# Privacidad y seguridad para personas usuarias

## Datos especialmente sensibles

- Cédula, dirección, teléfono y correo.
- Información de salud.
- Seguimientos y mensajes DECE.
- Calificaciones y asistencia.
- Estado financiero y comprobantes.
- Auditoría y eventos de seguridad.

## Regla de mínimo acceso

Aunque SAGAB permita abrir un dato, úselo solo para la tarea autorizada. No descargue “por si acaso”, no conserve copias personales y no use información para una finalidad diferente.

## Señales de posible incidente

- Aparecen estudiantes que no corresponden al rol/paralelo.
- Cambió una nota, asistencia o pago sin explicación.
- La cuenta se cierra repetidamente.
- Se recibe una solicitud de contraseña o token.
- La URL parece diferente a la institucional.
- Un archivo descargado pide ejecutar un programa.

Ante una señal, cierre sesión, conserve únicamente la hora/mensaje necesarios y contacte al responsable institucional.

---

# Glosario sencillo

| Término | Significado |
| --- | --- |
| Asignación docente | Relación que indica qué materia dicta un docente en un paralelo y período |
| Clase activa | Clase seleccionada por el docente para trabajar en los módulos |
| Paralelo | Nivel + sección + año lectivo |
| Parcial | Uno de los tres períodos de calificación mostrados por SAGAB |
| Entrega | Archivo enviado por estudiante/representante para un deber |
| Papeleta | Documento PDF de información académica |
| Obligación | Valor financiero registrado para un estudiante |
| Comprobante | Evidencia de pago pendiente de revisión administrativa |
| DECE | Departamento de Consejería Estudiantil |
| Auditoría | Historial de cambios y eventos de seguridad de solo lectura |
| Sesión | Período de acceso después de iniciar con credenciales |
| Rol | Perfil que determina las funciones disponibles |
| Enlace temporal | Dirección de activación, recuperación o descarga que vence y no debe compartirse |

---

# Lista final antes de salir

- [ ] Confirmé que la operación importante mostró éxito.
- [ ] Revisé que estudiante, período, parcial, fecha y paralelo eran correctos.
- [ ] No dejé PDFs o archivos sensibles abiertos.
- [ ] No compartí mi contraseña ni enlaces temporales.
- [ ] Cerré sesión desde el botón de SAGAB.
- [ ] Cerré el navegador si el equipo es compartido.

**Fin del manual de usuario.** Para soporte técnico e instalación consulte `docs/como-ejecutar-sagab.md`; para mantenimiento consulte `docs/manual-tecnico.md`.
