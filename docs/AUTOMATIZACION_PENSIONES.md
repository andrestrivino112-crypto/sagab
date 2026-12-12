# Pensiones y conciliación segura

El módulo conserva `rubro`, `obligacion_pago` y `pago`. ADMIN y SUPER_ADMIN configuran y verifican; estudiantes/representantes solo acceden a obligaciones y comprobantes propios. No se bloquea el acceso académico por deuda ni se añaden intereses.

## Obligaciones y saldos

Una política vincula pensión, período, meses inicial/final, valor base, día de vencimiento y anticipación de recordatorio. Puede habilitarse la generación automática. Becas/descuentos autorizados son porcentuales o fijos, dentro del período del alumno; el importe generado conserva una instantánea de base y descuento. Modificar una política no reescribe obligaciones históricas. El índice único alumno/rubro/mes impide duplicar cargos al reintentar o ejecutar procesos simultáneos.

El generador admite meses del período que no sean futuros. Se ejecuta periódicamente y puede repetirse manualmente. El saldo pendiente es `valor - suma(pagos APROBADO)`, nunca el valor del último pago. Un abono aprobado reduce el saldo sin marcar toda la obligación pagada. Una transferencia EN_REVISION no reduce el saldo. Los reportes y pantallas muestran total aprobado, pendiente, en revisión e historial.

Los rubros `OTRO` con tarifa cero admiten declarar el importe inicial cuando la obligación aún vale cero y no tiene pagos. Subir un comprobante no permite aumentar un cargo ya definido ni un rubro OTRO con tarifa fija. Ajustes retroactivos, anulaciones con efecto contable y reembolsos requieren política institucional y no se inventan mediante cambios de importe en cargas familiares.

## Estados preservados

| Concepto funcional | Persistencia actual |
| --- | --- |
| Pendiente / vencido / pagado / anulado | `obligacion_pago.estado`: PENDIENTE / VENCIDO / PAGADO / ANULADO. |
| Comprobante recibido / revisión | `pago.estado_revision = EN_REVISION`, archivo privado y notificación. |
| Confirmado / rechazado | APROBADO / RECHAZADO con actor y transición. |
| Conciliado | Movimiento bancario CONCILIADO, ligado a un único pago APROBADO. |
| Reembolsado | No se añade un estado sin política y asiento de devolución definidos; pendiente institucional. |

Los locks de obligación y pago serializan aprobaciones y conciliaciones. Repetir la misma decisión devuelve el resultado existente; una decisión contraria posterior se rechaza. El registro manual acepta `claveIdempotencia` acotada a actor/obligación y comprueba que importe y método coincidan. Una transferencia exige comprobante o movimiento validado; el endpoint de efectivo no sirve para eludir esa regla.

## CSV bancario

Formato UTF-8, máximo 2 MB y 5000 filas; no se requiere dependencia de Excel:

```csv
identificador,fecha,valor,moneda,referencia,codigo_estudiante
TRANSACCION_SINTETICA,2026-01-15,20.00,USD,REFERENCIA_SINTETICA,CODIGO_SINTETICO
```

Fecha ISO no futura, importe positivo con punto decimal y hasta dos decimales, USD e identificador único. Campos entre comillas admiten las reglas CSV. La importación se deduplica por cuenta/hash y cuenta/identificador; reutilizar un identificador con otros datos se rechaza.

**Importar un CSV no demuestra su origen bancario.** Los movimientos llegan EN_REVISION. Un administrador comprueba la fuente independiente y registra VALIDADO o RECHAZADO. Solo un movimiento VALIDADO puede conciliarse, bajo lock, con una obligación y opcionalmente su comprobante pendiente. El servidor usa el importe persistido, verifica el saldo y evita el uso doble. Las sugerencias comparan estudiante, saldo, importe y referencia; una sugerencia nunca confirma dinero por sí sola. No hay conexión automática real con bancos o pasarela de pago.

```mermaid
flowchart LR
  C[Comprobante privado] --> R[Pago EN_REVISION]
  CSV[CSV importado] --> M[Movimiento EN_REVISION]
  M --> V[Verificación independiente ADMIN]
  V --> VA[VALIDADO]
  VA --> CO[Conciliación transaccional]
  R --> CO
  CO --> P[Pago APROBADO · movimiento único]
  P --> S[Saldo actualizado + auditoría + aviso]
  C --> OCR[OCR opcional · sugerencias]
  OCR --> R
```

## OCR opcional

`ReceiptOcrProvider` tiene un adaptador HTTP deshabilitado por defecto. `SAGAB_OCR_ENABLED=true` exige `SAGAB_OCR_ENDPOINT` HTTPS fijo y un token privado `SAGAB_OCR_API_TOKEN`; en producción se lee de `SAGAB_OCR_API_TOKEN_FILE` mediante Docker secrets. Debe configurarse un servicio institucional compatible; no se presupone que una API comercial acepte este contrato.

El adaptador envía POST con los bytes originales del comprobante, MIME PDF/PNG/JPEG/WebP, `Authorization: Bearer` y `Accept: application/json`. Máximo 8 MB, sin redirecciones y respuesta JSON máxima 64 KB:

```json
{"importe":20.00,"fecha":"2026-01-15","referencia":"SINTETICA","confianza":0.95}
```

Importe/fecha/referencia pueden ser nulos; confianza obligatoria entre 0 y 1. Se rechazan importes no positivos, exceso de decimales, fecha futura y referencia excesiva o con controles. El resultado se guarda como sugerencia. **OCR nunca cambia el estado de pago ni de obligación.** Activarlo transmite documentos sensibles a ese servicio: la institución debe establecer contrato, acceso y retención antes de habilitarlo.

V46 mantiene NO_CONFIGURADO, PENDIENTE, ANALIZADO, ERROR o AGOTADO, con hasta cinco intentos y espera exponencial. Un administrador puede reintentar tras corregir el proveedor. La UI permite consultar estado/sugerencias desde la cola de comprobantes. **NO VERIFICADO**: servicio OCR externo; se prueban contrato, autorización y persistencia sin aprobar pagos.

## API y automatizaciones

Prefijo `/api/finanzas/automatizacion`, exclusivo ADMIN/SUPER_ADMIN:

| Ruta | Operación |
| --- | --- |
| GET, POST `/politicas` | Consultar / guardar política. |
| GET, POST `/beneficios` | Consultar por `idPolitica` / autorizar beneficio. |
| POST `/generar` | `{idPolitica,mes}`; resultado `creadas`. |
| POST `/importaciones` | Multipart `aliasCuenta`, `archivo`. |
| GET `/movimientos` | Pendientes, estados y sugerencias. |
| POST `/movimientos/{id}/revisar` | `{confirmar,observaciones}`. |
| POST `/movimientos/{id}/conciliar` | `{idObligacion,idPago?}`. |
| GET `/resumen?desde=...&hasta=...` | Recaudado, saldos, mora y revisiones. |
| GET `/tendencias?desde=...&hasta=...` | Recaudación mensual y comparación de los últimos 10 años lectivos. |
| GET, POST `/preferencias` | Avisos por rol. |
| GET `/capacidades` | Estado OCR y ausencia de conciliación automática. |

`GET /api/finanzas/analisis/{idPago}` comprueba propiedad; `POST .../{idPago}/reintentar` es administrativo. Los endpoints anteriores de finanzas siguen disponibles. V44 añade políticas, beneficios, movimientos, deduplicación, preferencias y transiciones mínimas; no reemplaza pagos existentes.

La generación y recordatorios financieros reevalúan periódicamente el estado persistido; las notificaciones usan claves de deduplicación transaccionales. La marca de mora se actualiza al arrancar y a las 02:00 America/Guayaquil. V47 añade trabajos de generación por política/mes y avisos por franja horaria, con lock `SKIP LOCKED`, hasta cinco intentos, espera exponencial y estado visible. Los errores se registran con códigos genéricos; el administrador puede consultar `GET /operacion` y solicitar `POST /operacion/reintentar` con `{clave}`. Un reintento conserva el mes original. El envío y la confirmación del trabajo comparten transacción.

El panel incluye recaudación mensual por rango, comparación entre años lectivos, saldos actuales y proporción de obligaciones vencidas. Exporta resumen y tendencias a CSV; los textos se escapan para impedir fórmulas al abrirlos en hojas de cálculo. El saldo por mes es una fotografía actual de los cargos emitidos, no una reconstrucción histórica al cierre de ese mes. Pasarelas, importación XLSX y reembolsos quedan pendientes de integración o política institucional.
