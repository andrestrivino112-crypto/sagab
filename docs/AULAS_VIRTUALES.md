# Aulas virtuales privadas

Se integra la agenda de clases con asignaciones existentes. DOCENTE gestiona sus asignaciones; ADMIN y SUPER_ADMIN administran sesiones. ESTUDIANTE accede a su curso activo; REPRESENTANTE puede consultar las sesiones de su representado; el ingreso a la reunión está reservado a estudiante, docente y administración. No existe un enlace público permanente como sustituto de la autorización.

## Proveedor elegido

Se implementa **JaaS, de 8x8**, mediante `VideoconferenciaProvider`. El backend firma JWT RS256 para una sala aleatoria concreta y un usuario autorizado. El token dura hasta cinco minutos y nunca supera el fin permitido de la sesión. Docente propietario y administración reciben moderación; estudiantes y representantes no. Se deshabilitan grabación, transmisión y transcripción en las credenciales emitidas. La clave RSA privada nunca llega al navegador; el JWT de reunión es una credencial efímera y la respuesta usa `no-store`.

La decisión permite una integración administrada sin mantener servidores de medios. El proveedor documenta permisos de moderación en JWT y salas específicas en [su contrato de integración](https://developer.8x8.com/jaas/docs/api-keys-jwt/). La cuenta, capacidad y condiciones comerciales deben validarse en la consola institucional. No se presupone un plan gratuito suficiente ni un precio fijo.

| Alternativa investigada | Implicaciones |
| --- | --- |
| Jitsi autohospedado | Control del servidor, autenticación y medios; exige operar Docker, TLS, red y capacidad de vídeo. Ver [guía oficial](https://jitsi.github.io/handbook/docs/devops-guide/devops-guide-docker/). No está implementado un adaptador. |
| BigBlueButton | Funciones de aula, pero exige un servidor dedicado y mayor infraestructura. La guía actual pide Ubuntu 24.04, 8 núcleos y 16 GB para producción. Ver [requisitos oficiales](https://docs.bigbluebutton.org/administration/install/). No está implementado un adaptador. |
| JaaS | Operación del vídeo por un proveedor; requiere cuenta, clave pública registrada, contrato y revisión de privacidad. Adaptador implementado, sesión externa NO VERIFICADA. |

No se usan salas públicas de meet.jit.si ni se afirma que un Cloudflare Tunnel HTTP transporte el vídeo UDP de un servidor Jitsi/BBB propio.

## Configuración

Por defecto `SAGAB_VIDEO_PROVIDER=DESHABILITADO`: la programación funciona y el acceso informa que falta configurar el proveedor. Para activar JaaS:

```dotenv
SAGAB_VIDEO_PROVIDER=JAAS
SAGAB_JAAS_APP_ID=vpaas-magic-cookie-REEMPLAZAR
SAGAB_JAAS_KEY_ID=REEMPLAZAR_CON_APPID/KEYID
SAGAB_JAAS_PRIVATE_KEY_FILE=/ruta/privada/jaas-key.pem
```

Los ejemplos son marcadores: el AppID real debe cumplir el formato del proveedor `vpaas-magic-cookie-...`. Genere una clave RSA de 4096 bits en PKCS8 fuera del repositorio y registre solo su parte pública en JaaS. Compose monta el archivo privado como solo lectura en `/run/secrets/sagab_jaas_private_key`; un error de configuración impide habilitar el proveedor. Revise permisos de lectura del UID 10001 y rote claves con un reinicio controlado.

## Flujo y API

Prefijo `/api/aulas-virtuales`:

| Método y ruta | Función |
| --- | --- |
| GET `?desde=YYYY-MM-DD&hasta=YYYY-MM-DD` | Agenda limitada por rol/curso; filtros opcionales `idAsignacion`, `idEstudiante`. |
| GET `/{id}` | Detalle con propiedad comprobada. |
| POST `/` · PUT `/{id}` | Programar / reprogramar con versión optimista. |
| POST `/{id}/cancelar` | `{version}`; cancelación idempotente. |
| PATCH `/{id}/actividad` | `{actividadPosterior}`: indicación posterior de trabajo/materiales. |
| POST `/{id}/recordatorios/reintentar` | Gestor propietario: recuperar avisos fallidos de una clase vigente. |
| GET `/proveedor` | Estado de configuración sin secretos. |
| POST `/{id}/acceso` | Autoriza curso y horario, devuelve acceso efímero. |

El frontend muestra horas institucionales y recibe horarios locales del dispositivo en los formularios. Las clases aparecen como `CLASE_VIRTUAL` en `/api/calendario`. La apertura del proveedor ocurre en una pestaña segura con `noopener,noreferrer` y política de referencia restrictiva.

V45 crea sesiones, evidencias y recordatorios. Se deduplican avisos y se reintentan fallos hasta cinco veces. Cancelar o reprogramar actualiza la agenda y evita enviar avisos obsoletos. Las evidencias registran **solicitudes de acceso**, no presencia efectiva: no se modifica automáticamente la asistencia académica. No se afirman grabaciones, duración efectiva ni recepción de webhooks; esas capacidades requieren una fase adicional con consentimiento, retención y validación del proveedor.

Verificación local: autorización, calendario, cancelación, configuración deshabilitada y contrato de firma en pruebas. **NO VERIFICADO**: audio/vídeo real, moderación en una cuenta contratada, concurrencia y límites comerciales del proveedor.
