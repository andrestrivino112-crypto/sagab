# Admisiones Andinas · sistema externo que integra con SAGAB por SOAP

Aplicación **separada** de SAGAB (Node ≥ 20, sin dependencias), con nombre, apariencia y puerto
propios. Representa un sistema de admisiones **ficticio** y solo usa datos inventados.

```sh
cd externo
npm start          # http://localhost:8090 (SAGAB en http://127.0.0.1:8080)
npm test
```

## Operaciones

| Pestaña | Operación SOAP | Qué hace |
| --- | --- | --- |
| Consultar matrícula | `consultarMatricula` | Busca por código (`EST-0001`) y muestra datos reales de SAGAB |
| Registrar aspirante | `importarMatriculas` | Crea el registro, que aparece en SAGAB con origen «Sistema externo (SOAP)» |
| Carga masiva | `cargarMatriculasMasivas` / `importarMatriculas` | Envía estudiantes ficticios por lotes, con progreso |

El sobre se construye como XML y se envía con `Content-Type: text/xml` a `POST /api/soap` con el
JWT de un administrador. La pantalla muestra el sobre enviado y el recibido; el enlace de
activación se oculta.

Los formularios validan mientras se escribe, muestran el error en cada campo y deshabilitan el
envío. La casilla **Enviar sin validar** salta esa barrera para demostrar el SOAP Fault del servidor.

## Configuración

| Variable | Defecto | Uso |
| --- | --- | --- |
| `SAGAB_URL` | `http://127.0.0.1:8080` | Destino. Solo local salvo `EXTERNO_PERMITIR_REMOTO=true` (use HTTPS) |
| `EXTERNO_PUERTO` | `8090` | Puerto de la interfaz (solo `127.0.0.1`) |
| `EXTERNO_CEDULA_INICIAL` | `3000000` | Primer número del rango de cédulas de la carga masiva |

## Carga masiva

`cargarMatriculasMasivas` crea fichas sin cuentas y requiere `SAGAB_SOAP_CARGA_MASIVA=true` en
SAGAB (deshabilitada por defecto; solo demostración local):

```sh
sh docs/ejemplos/carga-masiva/demo.sh up -d --build     # desde la raíz; backend en :8180
cd externo && SAGAB_URL=http://127.0.0.1:8180 npm start
```

Un único mensaje de 200 000 estudiantes (190 MB de XML) agota la memoria del backend, así que se
envía en lotes con reintentos y cancelación. Nginx limita `/api` a 2 MB: para lotes de 5 000 apunte
al backend.

## Arquitectura

```
src/
  domain/          cédula, reglas de validación, estudiante ficticio, contrato, plan de envío
  application/     Integracion (consultar y registrar) y EnvioMasivo
  infrastructure/  autenticación JWT, adaptador SOAP y salud
  interface/       servidor HTTP y página web
  main.js          raíz de composición
```

El servidor escucha solo en loopback, rechaza un `Host` ajeno, exige JSON y aplica CSP y `nosniff`.
La clave se usa en memoria: no se guarda ni se registra.
