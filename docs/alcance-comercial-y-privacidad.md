# Alcance comercial, privacidad y responsabilidades de SAGAB

**Versión del documento:** 24 de agosto de 2026  
**Propósito:** evitar que una instalación técnicamente correcta se venda o publique con un alcance que la arquitectura, la operación o la documentación jurídica todavía no soportan.

> Este documento es una guía técnica y operativa, no asesoría jurídica ni una certificación de cumplimiento. La institución y el proveedor deben validar cada obligación con su Delegado de Protección de Datos Personales y asesoría legal ecuatoriana antes de tratar información real.

## 1. Modalidad comercial soportada

SAGAB puede entregarse como **una instalación aislada por institución**. Cada cliente debe tener, como mínimo:

- su propia base PostgreSQL;
- su propio bucket o volumen de archivos;
- secretos JWT, firma de descargas, base, SMTP y túnel exclusivos;
- dominio, políticas Cloudflare, copias, logs y responsables separados;
- configuración institucional y contrato de tratamiento propios.

El esquema actual no tiene `tenant_id`, aislamiento por fila ni políticas RLS para separar colegios dentro de una misma base. Por ello **no está autorizada una modalidad SaaS multicliente compartida**. Habilitarla exige un proyecto independiente de arquitectura, migración, autorización, facturación, pruebas de aislamiento y respuesta a incidentes.

## 2. Qué se vende y qué no

La entrega comercial puede incluir licencia de uso, instalación, configuración, capacitación, mantenimiento y soporte, según el contrato. No debe prometer:

- ausencia total de defectos o disponibilidad ilimitada;
- cumplimiento legal automático por instalar el software;
- recuperación garantizada si no se contrataron y probaron copias/PITR;
- correo, dominio, almacenamiento o Cloudflare si esos servicios no forman parte del contrato;
- aislamiento multicliente en una base compartida;
- conservación indefinida de información.

El repositorio no debe distribuirse comercialmente hasta que su titular defina por escrito la titularidad del código, la licencia/EULA, las condiciones de garantía, el alcance del soporte, niveles de servicio, aceptación, actualizaciones de seguridad y terminación/devolución de datos. No se añade una licencia desde este proyecto porque esa decisión exige acreditar derechos sobre todas las contribuciones y activos.

## 3. Roles de protección de datos

Normalmente, la institución decide finalidades y medios esenciales y actúa como **responsable del tratamiento**. Si el vendedor aloja, mantiene o accede a datos por instrucciones de la institución, normalmente actuará como **encargado**. El contrato debe confirmar estos roles para el caso real.

La LOPDP exige medidas técnicas y organizativas adecuadas y protección desde el diseño; además, la relación responsable–encargado debe documentarse por escrito. Consulte la [Ley Orgánica de Protección de Datos Personales](https://www.registroficial.gob.ec/quinto-suplemento-al-registro-oficial-no-459/), su [Reglamento General](https://www.registroficial.gob.ec/tercer-suplemento-al-registro-oficial-no-435/) y la normativa vigente de la [Superintendencia de Protección de Datos Personales](https://spdp.gob.ec/resoluciones2/).

La Resolución SPDP-SPD-2025-0028-R incluye a instituciones educativas y tratamientos habituales de datos de menores entre los supuestos de designación de un Delegado de Protección de Datos Personales. La institución debe confirmar la designación, independencia y registro aplicables con base en el [texto oficial del reglamento](https://spdp.gob.ec/resolucion_028/).

## 4. Datos tratados y riesgo

SAGAB puede tratar datos de identificación y contacto, información académica, asistencia, mensajes, relaciones familiares, comprobantes y obligaciones de pago, archivos, eventos de seguridad y, en DECE/matrícula, datos de salud o situaciones de menores. Estos últimos requieren controles reforzados.

Antes del primer dato real se debe aprobar un inventario que indique para cada categoría:

| Elemento | Decisión obligatoria |
|---|---|
| Finalidad | Uso concreto y compatible, explicado en lenguaje claro |
| Base de legitimación | Fundamento validado; no asumir que todo requiere o admite consentimiento |
| Acceso | Roles autorizados y revisiones periódicas |
| Origen/destino | Quién entrega el dato y con quién puede compartirse |
| Retención | Plazo o criterio justificable, bloqueo legal y eliminación |
| Ubicación | País/región de servidor, backup, correo, logs y storage |
| Riesgo | Impacto sobre estudiantes, representantes y personal |
| Evidencia | Responsable que aprobó la decisión y fecha de revisión |

No deben inventarse plazos de retención dentro del código. Las migraciones crean políticas configurables y deshabilitadas hasta que exista esta matriz aprobada.

## 5. Documentos organizativos previos

La institución y el proveedor deben completar, como mínimo:

- aviso de privacidad para estudiantes, representantes y personal;
- registro de actividades de tratamiento e inventario de activos/proveedores;
- evaluación de riesgos y, cuando corresponda, evaluación de impacto previa;
- contrato responsable–encargado con instrucciones, confidencialidad, subencargados, ubicación, auditoría, incidentes, devolución/eliminación y conservación;
- procedimiento verificable para acceso, rectificación, actualización, eliminación, oposición, suspensión y portabilidad cuando apliquen;
- procedimiento de alta/baja/cambio de roles y revisión trimestral de accesos;
- plan de incidentes con responsables, canal, evidencias y evaluación/notificación legal;
- política de respaldo, RPO, RTO, restauración, continuidad y destrucción segura;
- capacitación y compromisos de confidencialidad del personal autorizado;
- designación y datos de contacto del Delegado de Protección de Datos Personales cuando corresponda.

## 6. Subencargados y servicios externos

Correo SMTP, Cloudflare, hosting, PostgreSQL administrado, monitoreo y S3/R2 pueden recibir o transportar datos. Antes de activarlos se debe registrar proveedor, finalidad, región, categorías tratadas, contrato, subencargados, retención, cifrado, transferencia internacional si aplica y mecanismo de salida. No use cuentas personales para servicios de producción.

## 7. Puerta de salida comercial

Una instalación solo puede marcarse **APROBADA PARA PRODUCCIÓN** cuando exista evidencia de todos estos puntos:

- [ ] Contrato, licencia/EULA, alcance y aceptación firmados.
- [ ] Instalación exclusiva para el cliente; secretos nuevos y administrados fuera de Git.
- [ ] Dominio HTTPS y túnel administrado; Access/WAF/rate limiting según el modelo de acceso.
- [ ] Cuenta administradora única creada por bootstrap de un solo uso; semillas conocidas inactivas.
- [ ] SMTP y entrega de activación/recuperación probados de extremo a extremo.
- [ ] Flyway validó instalación limpia y actualización desde v36 sin pérdida.
- [ ] Backup cifrado y restauración de base **y archivos** ensayados; RPO/RTO medidos.
- [ ] Alertas, métricas, logs centralizados, espacio y vencimiento de certificados supervisados.
- [ ] Matriz de retención, aviso, contratos de tratamiento, DPD y evaluación de riesgos aprobados.
- [ ] Pruebas de autorización negativas, concurrencia financiera y descarga segura en verde.
- [ ] Inventario/SBOM, revisión de dependencias y proceso de parches documentados.
- [ ] Manual de usuario, soporte, recuperación y capacitación entregados al cliente.
- [ ] Acta de aceptación firmada sin excepciones críticas o altas.

Si una casilla falta, el sistema puede utilizarse en un entorno de preparación con datos sintéticos, pero no debe abrirse a usuarios reales ni anunciarse como producción.

## 8. Salida o terminación del cliente

El contrato debe definir quién solicita y autoriza la exportación, su formato, cifrado y canal; la fecha de corte; el tratamiento de copias y retenciones legales; la destrucción verificable; la revocación de accesos, túneles y claves; y el acta final. Nunca se reutiliza una base, bucket, dominio o secreto de un cliente para otro.

