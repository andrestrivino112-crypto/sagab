# SAGAB · Conector externo de carga masiva

Sistema independiente (Node ≥ 20, **sin dependencias**) que genera estudiantes **ficticios** y los envía a
SAGAB por SOAP en lotes, con progreso en vivo. Usa la misma estética Aero que el frontend de SAGAB.

## Por qué por lotes

Medición documentada en `docs/ejemplos/carga-masiva/LEEME.md`: un único mensaje de 200 000 estudiantes
(190 MB de XML) provoca `OutOfMemoryError` en SAGAB. El conector envía 200 000 como 40 mensajes de 5 000
(≈ 4,8 MB), con 2 en paralelo, reintentos con retroceso exponencial y cancelación.

## Uso

```sh
# 1. SAGAB con la operación de carga masiva habilitada (solo demostración local)
sh docs/ejemplos/carga-masiva/demo.sh up -d --build      # backend en 127.0.0.1:8180

# 2. Conector
cd externo
SAGAB_URL=http://127.0.0.1:8180 npm start                # http://localhost:8090
npm test
```

Abra <http://localhost:8090>, indique un administrador de SAGAB y pulse **Iniciar envío**.
Nginx limita `/api` a 2 MB: para lotes de 5 000 apunte al backend; por Nginx use lotes ≤ 2 000.

| Variable | Defecto | Uso |
| --- | --- | --- |
| `SAGAB_URL` | `http://127.0.0.1:8080` | Destino. Solo local salvo `EXTERNO_PERMITIR_REMOTO=true` (use HTTPS) |
| `EXTERNO_PUERTO` | `8090` | Puerto de la interfaz (solo `127.0.0.1`) |
| `EXTERNO_CEDULA_INICIAL` | `3000000` | Primer número del rango de cédulas; se avanza solo tras cada envío |

Operaciones: `masiva` (`cargarMatriculasMasivas`, fichas sin cuentas, requiere `SAGAB_SOAP_CARGA_MASIVA=true`)
y `matriculas` (`importarMatriculas`, 100 por mensaje, crea cuentas e invitaciones).

## Arquitectura (SOLID)

```
src/
  domain/          reglas puras: cédula, estudiante ficticio, contrato SOAP, PlanEnvio, errores
  application/     EnvioMasivo (caso de uso): depende de puertos fuente / gateway / observador
  infrastructure/  SagabAuth (JWT), SagabSoapGateway + SobreSoap (adaptador SOAP), SagabSalud
  interface/       http (servidor, SesionEnvio) y web (HTML/CSS/JS)
  main.js          raíz de composición: único lugar que conoce las clases concretas
```

- **S**: cada clase tiene una razón de cambio (generar, construir XML, autenticar, orquestar, difundir estado).
- **O**: una operación SOAP nueva es una entrada en `OPERACIONES`; otra fuente de datos reemplaza `GeneradorEstudiantes`.
- **L/I**: puertos mínimos (`lotes()`, `enviarLote()`, `publicar()`); los dobles de prueba los sustituyen sin cambios.
- **D**: `EnvioMasivo` no importa infraestructura; recibe sus dependencias por constructor.

## Seguridad y privacidad

Datos 100 % ficticios (`example.com`). La clave se usa solo en memoria, no se registra ni se devuelve en el
estado. El servidor escucha solo en loopback, rechaza `Host` ajeno, exige JSON, aplica CSP y `nosniff`.
La UI escribe con `textContent` (sin HTML sin sanitizar).

## Verificación

- `npm test`: 11 pruebas (dominio, orden de campos contra `matriculas.xsd`, reintentos, cancelación, JWT
  vencido y 20 000 estudiantes contra un SAGAB simulado).
- Lotes de 5 000 (`masiva`) y de 100 (`matriculas`) validados con `xmllint --schema matriculas.xsd`.
- **NO VERIFICADO**: envío de 200 000 contra el backend real de SAGAB (no estaba levantado en esta sesión).
