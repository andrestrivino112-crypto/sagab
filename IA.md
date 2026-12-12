# Uso de inteligencia artificial en SAGAB

> **Pendiente de completar por el estudiante antes de la revisión:** los bloques marcados con
> `COMPLETAR` en las secciones 4, 5 y 6. Solo quien entrega el proyecto puede escribirlos.

## 1. Herramientas y versión

| Herramienta | Versión | Modelos usados |
| --- | --- | --- |
| Claude Code (CLI y extensión de VS Code, de Anthropic) | 2.1.339 a 2.1.345 | Claude Sonnet 5.5 y Claude Opus 5.5 |

`COMPLETAR`: otras herramientas de IA usadas en etapas anteriores del proyecto, o «ninguna».

## 2. Para qué se usó

- Analizar el estado del sistema y explicar cómo recibía datos masivos.
- Añadir el servicio SOAP de matrícula (contrato XSD, endpoint, validaciones y SOAP Fault).
- Construir el sistema externo de [`externo/`](externo/) y la carga masiva de prueba.
- Adaptar el proyecto a los requisitos de la materia: rutas `/api/v1`, códigos HTTP y
  `ApiError`, formularios reactivos, migración `V48`, `bd.sql`, diagrama ER, colección de
  peticiones, pruebas y documentación.

## 3. Tres prompts principales (copiados como se escribieron)

**Prompt 1 · análisis de SOAP** (2026-12-08)

```text
este es sagab es el sistema de gestion academica y ahora quier que revises si esta en soap para poder recivir datos masivos y me expliques como los va a recivir y que formatos
```

**Prompt 2 · sistema externo** (2026-12-11)

```text
este sistema sagab ya tiene el soap quiero que siguiendo la estructura solid y arquitectura y la misma estetica hagas un sistema externo para mandar 200mil datos al sistema sagab  para mostral a inge y me califique tienes 10 minutos
```

**Prompt 3 · requisitos del proyecto** (2026-12-11)

```text
quiero que este proyecto sagab cumpla con todos los requisitos de proyecto.md y cuando termines eso sube al git de sagab que ya esta creado actualiza y sube de forma profesional con capturas y todo lo necesario no subas informacion personal ni contraseñas solo lo necesario para que revise el inge
```

## 4. Qué generó la IA y qué modificó el estudiante

**Generado por la IA** en las sesiones anteriores:

- Servicio SOAP: `backend/.../modules/students/soap/` y `resources/soap/matriculas.xsd`.
- Sistema externo: `externo/`.
- Migración `database/migrations/V48__requisitos_crud_identidad_origen_y_checks.sql`.
- Contrato de errores (`ApiError`, `@RestControllerAdvice`) y rutas `/api/v1`.
- Formularios con React Hook Form y Zod (`frontend/src/forms/`).
- `bd.sql`, `docs/er/`, `docs/coleccion/` y este archivo (salvo lo marcado como `COMPLETAR`).

**Modificado por el estudiante:**

`COMPLETAR` con un ejemplo concreto: archivo, qué hacía el código de la IA, qué se cambió y por qué.

## 5. Un error de la IA y cómo se corrigió

**Error:** al pasar el formulario de cambio de contraseña a React Hook Form, la IA sustituyó la
llamada a `passwordLengthIsValid` (la regla compartida de longitud) por una validación escrita de
otra forma.

**Cómo se detectó:** falló la prueba de contrato `npm run test:super-admin`, que exige esa llamada.

**Corrección:** se restauró `passwordLengthIsValid` dentro del esquema de Zod en
`CambiarClave.tsx` y `CompletarCredencial.tsx`, sin modificar la prueba.

**Segundo caso:** las primeras instrucciones de `bd.sql` para activar el administrador olvidaban
poner `debe_cambiar_clave = false`, así que el inicio de sesión respondía 401. Se detectó al
arrancar el backend contra esa base y se corrigió la cabecera del archivo.

Los dos se detectaron con pruebas ejecutadas durante la sesión de trabajo con la IA.
`COMPLETAR`: un error que haya detectado personalmente el estudiante.

## 6. Partes escritas sin IA

`COMPLETAR`: módulos, archivos o decisiones hechos sin asistencia, o «ninguna».
