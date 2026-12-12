# Carga masiva de prueba y consulta en DBeaver

Solo para la demostración local (`sagab-csvdemo`). La pantalla y el servicio SOAP admiten hasta 100
estudiantes; este cargador inserta volúmenes grandes directamente en PostgreSQL y **no crea cuentas
de acceso ni enlaces de activación**.

## Formato

CSV en UTF-8, separado por `,` o `;`, con la cabecera de `frontend/public/ejemplo-matriculas.csv`.

| Columna | Regla |
| --- | --- |
| `estudianteNombres`, `estudianteApellidos` | 3 a 80 caracteres |
| `estudianteCedula` | Cédula ecuatoriana válida, única |
| `fechaNacimiento` | `AAAA-MM-DD`, pasada |
| `genero` | `M`, `F` u `O` |
| `nivel`, `seccion`, `anioLectivo` | `1° BGU`, `2° BGU` o `3° BGU`; `A` o `B`; `2025-2026` |
| `institucionProcedencia` | Opcional |
| `direccion` | 8 a 150 caracteres |
| `telefonoEstudiante` | Opcional |
| `tipoSangre` | Opcional: `A+`, `A-`, `B+`, `B-`, `AB+`, `AB-`, `O+`, `O-` |
| `condicionMedica` | Opcional, hasta 500 |
| `representanteNombres`, `representanteApellidos` | 3 a 80 caracteres |
| `representanteCedula` | Cédula válida, distinta de la del estudiante |
| `parentesco` | Hasta 30 |
| `representanteEmail` | Correo |
| `representanteTelefono` | `09XXXXXXXX` o fijo `0[2-7]XXXXXXX` |
| `contactoEmergencia` | 5 a 150 |
| `documentos` | Exactamente `cedula_est\|partida\|foto\|conducta` |

## Generar y cargar

Desde la raíz del repositorio, con la demostración levantada:

```sh
python3 docs/ejemplos/carga-masiva/generar-csv.py 100000 ../mis-datos.csv 2000000
sh docs/ejemplos/carga-masiva/cargar.sh ../mis-datos.csv
```

El tercer argumento fija las cédulas; use `2000000`, `3000000`... para no repetir cargas. Si hay un
error, no se guarda nada y se muestran las primeras líneas rechazadas.

## DBeaver

Levante la base con el puerto local `5440`:

```sh
SAGAB_CORS=http://localhost:8188 SAGAB_PUBLIC_URL=http://localhost:8188 SAGAB_INVITATION_DELIVERY=ADMIN_LINK \
docker compose -p sagab-csvdemo --env-file .env -f compose.yaml -f compose.demo.yaml \
  -f docs/ejemplos/carga-masiva/compose.dbeaver.yaml up -d
```

Conexión PostgreSQL: host `127.0.0.1`, puerto `5440`, base `sagab`, usuario `dbeaver_lectura`
(solo lectura; la clave se define al crear el rol y no se guarda en el repositorio).

```sql
SELECT count(*) FROM sagab.estudiante;
SELECT * FROM sagab.estudiante ORDER BY id_estudiante DESC LIMIT 200;
SELECT p.nivel, p.seccion, count(*) FROM sagab.estudiante e
  JOIN sagab.paralelo p USING (id_paralelo) GROUP BY 1, 2 ORDER BY 1, 2;
```

## Carga masiva por SOAP y punto de ruptura

La operación `cargarMatriculasMasivas` recibe todo el lote en un mensaje, en una sola transacción, y
registra fichas **sin cuentas de acceso**. Está deshabilitada por defecto
(`SAGAB_SOAP_CARGA_MASIVA=false`); `demo.sh` la activa con 4 GB de memoria para Java.

```sh
sh docs/ejemplos/carga-masiva/demo.sh up -d --build
python3 docs/ejemplos/carga-masiva/punto-de-ruptura.py demo.admin               # 1 000 a 100 000
python3 docs/ejemplos/carga-masiva/punto-de-ruptura.py demo.admin 175000 200000 # tamaños propios
SAGAB_CARGA_HEAP=2g sh docs/ejemplos/carga-masiva/demo.sh up -d                 # otra memoria
```

Medición del 2026-12-08 (equipo de 8 hilos y 15 GB, Java con 4 GB), una ejecución por tamaño:

| Estudiantes | XML (MB) | Segundos | RAM pico del contenedor (MB) | Resultado |
| ---: | ---: | ---: | ---: | --- |
| 100 | 0,1 | 1,2 | 784 | Correcto |
| 1 000 | 1,0 | 1,8 | 760 | Correcto |
| 10 000 | 9,5 | 9,1 | 1275 | Correcto |
| 25 000 | 23,8 | 23,3 | 1994 | Correcto |
| 50 000 | 47,6 | 38,1 | 2416 | Correcto |
| 100 000 | 95,2 | 84,4 | 4389 | Correcto |
| 150 000 | 142,9 | 125,3 | 4575 | Correcto |
| 175 000 | 166,7 | 149,3 | 4520 | Correcto |
| 200 000 | 190,5 | 87,1 | 4744 | `OutOfMemoryError`, nada guardado |

Causa: el mensaje SOAP completo se carga en memoria antes de procesarlo. La prueba va directo al
backend porque Nginx limita `/api` a 2 MB y 120 segundos.
