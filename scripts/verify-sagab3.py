#!/usr/bin/env python3
"""Aceptación real en una instalación Docker aislada, con datos sintéticos y sin exponer DB."""
import base64
import concurrent.futures
import datetime as dt
import json
import os
from pathlib import Path
import secrets
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[1]
CONTAINER = "sagab3-review-database-1"
BASE = os.environ.get("SAGAB_REVIEW_URL", "http://127.0.0.1:8080").rstrip("/")
if BASE not in ("http://127.0.0.1:8080", "http://127.0.0.1:8088", "http://127.0.0.1:18088"):
    raise RuntimeError("La aceptación solo admite orígenes loopback explícitos")
STATE = Path("/tmp/sagab3-review-state.json")
PASSFILE = Path("/tmp/sagab3-test-password")

def sql(query):
    result = subprocess.run(["docker", "exec", "-i", CONTAINER, "psql", "-X", "-U", "postgres", "-d", "sagab", "-At", "-v", "ON_ERROR_STOP=1"], input=query, text=True, capture_output=True)
    if result.returncode:
        raise RuntimeError("Falló una comprobación SQL de aceptación: " + result.stderr[-1000:])
    return result.stdout.strip()

def request(method, path, token=None, body=None, expect=200, raw=False, content_type=None, _retry=0):
    headers = {"Accept": "text/html" if path.endswith(".html") else "application/json"}
    if token: headers["Authorization"] = "Bearer " + token
    if body is not None and not raw:
        body = json.dumps(body).encode(); headers["Content-Type"] = "application/json"
    if content_type: headers["Content-Type"] = content_type
    req = urllib.request.Request(BASE + path, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as response:
            status = response.status; data = response.read()
    except urllib.error.HTTPError as error:
        status = error.code; data = error.read()
    if status == 429 and path == "/api/auth/login" and _retry < 6:
        time.sleep(13)
        return request(method,path,token,body,expect,raw=True,content_type=headers.get("Content-Type"),_retry=_retry+1)
    accepted = expect if isinstance(expect, tuple) else (expect,)
    if status not in accepted:
        try: message = json.loads(data).get("mensaje", "Sin mensaje público")
        except (ValueError, AttributeError): message = "Respuesta inesperada"
        raise AssertionError(f"{method} {path}: HTTP {status}, esperado {accepted}. {message}")
    if not data: return None
    try: return json.loads(data)
    except ValueError: return data

def multipart(fields, filename, contents, field="archivo", mime="text/csv"):
    boundary = "SAGABTest" + uuid.uuid4().hex
    chunks = []
    for key, value in fields.items():
        chunks.extend([f"--{boundary}\r\nContent-Disposition: form-data; name=\"{key}\"\r\n\r\n{value}\r\n".encode()])
    chunks.extend([f"--{boundary}\r\nContent-Disposition: form-data; name=\"{field}\"; filename=\"{filename}\"\r\nContent-Type: {mime}\r\n\r\n".encode(), contents, f"\r\n--{boundary}--\r\n".encode()])
    return b"".join(chunks), f"multipart/form-data; boundary={boundary}"

def setup():
    label = subprocess.check_output(["docker", "inspect", "--format", '{{index .Config.Labels "com.docker.compose.project"}}', CONTAINER], text=True).strip()
    if label != "sagab3-review": raise RuntimeError("Solo se admite el proyecto aislado sagab3-review")
    if int(sql("SELECT count(*) FROM sagab.usuario WHERE username NOT LIKE 'ci_%' AND estado='ACTIVO';")):
        raise RuntimeError("La base contiene cuentas activas ajenas a la aceptación; no se modificará")
    if not PASSFILE.exists():
        PASSFILE.write_text(secrets.token_urlsafe(32)); PASSFILE.chmod(0o600)
    password = PASSFILE.read_text()
    generated = subprocess.run(["htpasswd", "-niB", "-C", "12", "ci"], input=password+"\n", text=True, capture_output=True, check=True)
    password_hash = generated.stdout.strip().split(":",1)[1]
    env = {**os.environ, "SAGAB_TEST_HASH": password_hash}
    process = subprocess.run(["docker", "exec", "-e", "SAGAB_TEST_HASH", "-i", CONTAINER, "psql", "-X", "-U", "postgres", "-d", "sagab", "-v", "ON_ERROR_STOP=1"], input=(ROOT / "scripts/sagab3-fixture.sql").read_text(), text=True, capture_output=True, env=env)
    if process.returncode: raise RuntimeError("No se pudieron crear los fixtures sintéticos: " + process.stderr[-1000:].replace(password,"[redactado]").replace(password_hash,"[redactado]"))
    accounts = ["ci_super", "ci_admin", "ci_teacher", "ci_teacher_other", "ci_student", "ci_other", "ci_parent"]
    tokens = {name: request("POST", "/api/auth/login", body={"usuario": name, "password": password})["accessToken"] for name in accounts}
    ids = json.loads(sql("""SELECT json_build_object(
      'estudiante',(SELECT id_estudiante FROM sagab.estudiante WHERE codigo='CI-STU-A'),
      'otro',(SELECT id_estudiante FROM sagab.estudiante WHERE codigo='CI-STU-B'),
      'asignacion',(SELECT a.id_asignacion FROM sagab.asignacion_docente a JOIN sagab.docente d USING(id_docente) JOIN sagab.usuario u USING(id_usuario) WHERE u.username='ci_teacher'),
      'rubro',(SELECT id_rubro FROM sagab.rubro WHERE nombre='CI Pensión'),
      'periodo',(SELECT id_periodo FROM sagab.periodo_academico WHERE nombre='CI SAGAB 3'))::text;"""))
    state = {"tokens": tokens, "ids": ids}; STATE.write_text(json.dumps(state)); STATE.chmod(0o600)
    return state

def validar_matriculas(admin, docente):
    def cedula_sintetica():
        base = "010" + f"{secrets.randbelow(1_000_000):06}"
        digitos = [int(n) * (2 if i % 2 == 0 else 1) for i, n in enumerate(base)]
        return base + str((-sum(n - 9 if n > 9 else n for n in digitos)) % 10)

    cedula = cedula_sintetica()
    datos = {"estudianteNombres": "Alumno CI", "estudianteApellidos": "Prueba Matrícula",
             "estudianteCedula": cedula, "fechaNacimiento": "2012-01-01", "genero": "O",
             "nivel": "CI Curso", "seccion": "A", "anioLectivo": "2026-2027",
             "direccion": "Dirección sintética", "contactoEmergencia": "Contacto sintético 0990000001",
             "representanteNombres": "Contacto CI", "representanteApellidos": "Prueba CI",
             "representanteCedula": cedula_sintetica(), "parentesco": "OTRO",
             "representanteEmail": "familia@example.invalid", "representanteTelefono": "0990000000",
             "documentos": ["cedula_est", "partida", "foto", "conducta"]}
    request("GET", "/api/v1/matriculas", docente, expect=403)
    request("GET", "/api/v1/matriculas?tamano=101", admin, expect=400)
    request("GET", "/api/v1/matriculas?orden=INVALIDO", admin, expect=400)
    alta = request("POST", "/api/v1/matriculas", admin, datos, expect=201)
    ruta = f'/api/v1/matriculas/{alta["idEstudiante"]}'
    consulta = f"/api/v1/matriculas?q={cedula}&paralelo=A&orden=RECIENTES&tamano=1"
    primera = request("GET", consulta, admin)
    assert primera["totalElementos"] == 1 and primera["contenido"][0]["codigo"] == alta["codigo"]
    assert "condicionMedica" not in primera["contenido"][0]
    assert not request("GET", consulta + "&pagina=1", admin)["contenido"]
    cambios = {"direccion": "Dirección actualizada", "contactoEmergencia": "Contacto actualizado 0990000002"}
    request("PUT", ruta, docente, cambios, expect=403)
    request("PUT", ruta, admin, {**cambios, "direccion": "X"}, expect=400)
    assert request("PUT", ruta, admin, cambios)["direccion"] == cambios["direccion"]
    assert request("GET", ruta, admin)["contactoEmergencia"] == cambios["contactoEmergencia"]
    request("DELETE", ruta, docente, expect=403)
    request("DELETE", ruta, admin, expect=204)
    request("DELETE", ruta, admin, expect=204)
    request("GET", ruta, admin, expect=404)
    assert request("GET", consulta, admin)["totalElementos"] == 0
    if alta["enlaceActivacion"]:
        token = alta["enlaceActivacion"].split("token=", 1)[1]
        request("POST", "/api/auth/activacion/completar", body={
            "token": token, "claveNueva": secrets.token_urlsafe(24)}, expect=404)
    print("OK matrícula: alta, filtros, páginas, permisos, edición, baja y revocación de la activación")

def esperar_api():
    for attempt in range(90):
        try:
            with urllib.request.urlopen(BASE+"/api/auth/me",timeout=2): pass
        except urllib.error.HTTPError as error:
            if error.code == 401: return
            if error.code not in (502,503): raise
        except (urllib.error.URLError,TimeoutError,OSError): pass
        time.sleep(1)
    raise RuntimeError("La API no quedó disponible para aceptación")

def main():
    esperar_api()
    state = setup(); tokens = state["tokens"]; ids = state["ids"]
    if "--fixture-only" in sys.argv:
        print("Fixtures sintéticos preparados. Credenciales efímeras fuera del repositorio."); return
    teacher, student, other, parent, admin = [tokens[k] for k in ["ci_teacher", "ci_student", "ci_other", "ci_parent", "ci_admin"]]
    now = dt.datetime.now(dt.timezone.utc); run = uuid.uuid4().hex[:8]
    question = {"id":"q1","tipo":"OPCION_UNICA","enunciado":"Seleccione A","seccion":"CI","puntos":1,"obligatoria":True,"formula":"","idImagen":None,"opciones":[{"id":"a","texto":"A"},{"id":"b","texto":"B"}],"columnaDerecha":[],"correctas":["a"],"sensibleMayusculas":False}
    def create(questions=None, publication="INMEDIATO", attempts=1):
        body = {"idAsignacion":ids["asignacion"],"titulo":"CI Evaluación "+run,"descripcion":"Aceptación sintética","instrucciones":"CI","parcial":1,"apertura":(now-dt.timedelta(minutes=1)).isoformat(),"cierre":(now+dt.timedelta(hours=1)).isoformat(),"duracionMinutos":30,"intentosMaximos":attempts,"mezclarPreguntas":True,"mezclarOpciones":True,"mostrarCorrectas":True,"publicacionResultados":publication,"preguntas":questions or [question],"revision":0}
        created = request("POST","/api/evaluaciones",teacher,body)
        return request("POST",f'/api/evaluaciones/{created["idEvaluacion"]}/publicar',teacher)
    def start(evaluation): return request("POST",f'/api/evaluaciones/{evaluation["idEvaluacion"]}/intentos',student,{"solicitud":str(uuid.uuid4())})
    def save(attempt, answers): return request("PUT",f'/api/evaluaciones/intentos/{attempt["idIntento"]}/respuestas',student,{"revision":attempt["revision"],"respuestas":answers})

    validar_matriculas(admin, teacher)
    evaluation = create(); eid = evaluation["idEvaluacion"]
    request("POST",f"/api/evaluaciones/{eid}/intentos",other,{"solicitud":str(uuid.uuid4())},expect=403)
    attempt = start(evaluation); aid = attempt["idIntento"]
    assert not attempt["correctas"] and "correctas" not in attempt["preguntas"][0]
    request("GET",f"/api/evaluaciones/intentos/{aid}",other,expect=403)
    attempt = save(attempt,{"q1":["a"]})
    recovered = request("GET",f"/api/evaluaciones/intentos/{aid}",student)
    assert recovered["respuestas"] == {"q1":["a"]} and recovered["venceEn"] == attempt["venceEn"]
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        delivered = list(pool.map(lambda _: request("POST",f"/api/evaluaciones/intentos/{aid}/entregar",student), range(2)))
    assert all(r["notaOficial"] == 10 and not r["correctas"] for r in delivered)
    hoja = request("GET", f"/api/evaluaciones/{eid}/plantilla.html", teacher)
    assert question["enunciado"].encode() in hoja and b"correctas" not in hoja
    request("GET", f"/api/evaluaciones/{eid}/plantilla.html", tokens["ci_teacher_other"], expect=403)
    pagina = request("GET", f"/api/evaluaciones/{eid}/resultados/pagina?estado=CORREGIDO&tamano=1", teacher)
    assert pagina["filas"]["contenido"][0]["idsIntentos"] == [aid]
    assert pagina["totales"]["promedio"] == 10 and pagina["preguntas"][0]["corregidas"] == 1
    vacia = request("GET", f"/api/evaluaciones/{eid}/resultados/pagina?q=SinCoincidencia", teacher)
    assert not vacia["filas"]["contenido"] and vacia["totales"] == pagina["totales"]
    rows = request("GET",f'/api/tareas/{evaluation["idTarea"]}/entregas',teacher)
    canonical = next(e for e in rows if e["idEstudiante"] == ids["estudiante"])
    assert canonical["nota"] == 10 and canonical["evaluacion"]
    request("POST",f'/api/tareas/entregas/{canonical["idEntrega"]}/revisar',teacher,{"nota":1},expect=400)
    request("GET",f'/api/evaluaciones/estudiante/{ids["otro"]}',parent,expect=403)
    print("OK evaluación: permisos, reconexión, corrección, nota canónica y entrega concurrente idempotente")

    long = {**question,"id":"q2","tipo":"RESPUESTA_LARGA","enunciado":"Explique","opciones":[],"correctas":[]}
    human = create([question,long]); work = save(start(human),{"q1":["a"],"q2":["Respuesta sintética"]})
    pending = request("POST",f'/api/evaluaciones/intentos/{work["idIntento"]}/entregar',student)
    assert pending["notaOficial"] is None and pending["estado"] == "PENDIENTE_REVISION"
    revised = request("POST",f'/api/evaluaciones/intentos/{work["idIntento"]}/revision',teacher,{"puntos":{"q2":1},"observacion":"Revisión CI"})
    assert revised["notaOficial"] == 10
    print("OK revisión humana: no se publica una nota incompleta")
    retry_eval = create([question,long],attempts=2)
    first = save(start(retry_eval),{"q1":["b"],"q2":["Primera respuesta CI"]})
    request("POST",f'/api/evaluaciones/intentos/{first["idIntento"]}/entregar',student)
    second = save(start(retry_eval),{"q1":["a"],"q2":["Segunda respuesta CI"]})
    request("POST",f'/api/evaluaciones/intentos/{second["idIntento"]}/entregar',student)
    still_pending = request("POST",f'/api/evaluaciones/intentos/{second["idIntento"]}/revision',teacher,{"puntos":{"q2":1},"observacion":"Revisión CI"})
    assert still_pending["notaOficial"] is None
    request("POST",f'/api/evaluaciones/intentos/{first["idIntento"]}/revision',teacher,{"puntos":{"q2":0},"observacion":"Revisión CI"})
    assert request("GET",f'/api/evaluaciones/intentos/{second["idIntento"]}',student)["notaOficial"] == 10
    print("OK múltiples intentos: espera todas las revisiones y consolida la mejor nota")


    hidden = create(publication="MANUAL"); work = save(start(hidden),{"q1":["a"]})
    finished = request("POST",f'/api/evaluaciones/intentos/{work["idIntento"]}/entregar',student)
    assert finished["notaOficial"] is None and finished["puntosObtenidos"] is None
    request("POST",f'/api/evaluaciones/{hidden["idEvaluacion"]}/resultados/publicar',teacher)
    assert request("GET",f'/api/evaluaciones/intentos/{work["idIntento"]}',student)["notaOficial"] == 10
    expired = create(); work = save(start(expired),{"q1":["b"]}); deadline_id = int(work["idIntento"])
    sql(f"UPDATE sagab.evaluacion_intento SET iniciado_en=now()-interval '2 minutes',vence_en=now()-interval '1 minute' WHERE id_intento={deadline_id};")
    request("PUT",f"/api/evaluaciones/intentos/{deadline_id}/respuestas",student,{"revision":work["revision"],"respuestas":{"q1":["a"]}},expect=409)
    assert request("GET",f"/api/evaluaciones/intentos/{deadline_id}",student)["notaOficial"] == 1
    print("OK publicación y plazo: el servidor rechaza respuestas tardías y conserva la escala vigente")

    rubro_name = "CI Pensión " + run
    ids["rubro"] = int(sql(f"INSERT INTO sagab.rubro(tipo,nombre,valor,anio_lectivo) VALUES('PENSION','{rubro_name}',100,'2026-2027') RETURNING id_rubro;" ).splitlines()[0])
    policy = request("POST","/api/finanzas/automatizacion/politicas",admin,{"idPeriodo":ids["periodo"],"idRubro":ids["rubro"],"valorBase":100,"mesInicio":"2026-09-01","mesFin":"2027-08-01","diaVencimiento":28,"diasRecordatorio":3,"automatica":False})
    request("POST","/api/finanzas/automatizacion/beneficios",admin,{"idPolitica":policy["id"],"idEstudiante":ids["estudiante"],"categoria":"BECA","tipo":"PORCENTAJE","valor":20,"mesInicio":"2026-09-01","mesFin":"2027-08-01"})
    month = dt.datetime.now(dt.timezone(dt.timedelta(hours=-5))).date().replace(day=1).isoformat()
    generation = {"idPolitica":policy["id"],"mes":month}
    request("POST","/api/finanzas/automatizacion/generar",admin,generation)
    assert request("POST","/api/finanzas/automatizacion/generar",admin,generation)["creadas"] == 0
    obligations = request("GET",f'/api/finanzas/estudiante/{ids["estudiante"]}',parent)
    obligation = next(o for o in obligations if o["mes"] == month and o["rubro"] == rubro_name)
    assert obligation["valor"] == 80
    oid = obligation["idObligacion"]; payment = {"idObligacion":oid,"valorPagado":20,"metodo":"EFECTIVO","claveIdempotencia":"ci-"+run}
    request("POST","/api/finanzas/pagos",admin,payment)
    repeated = request("POST","/api/finanzas/pagos",admin,payment)
    assert repeated["totalAprobado"] == 20 and repeated["saldoPendiente"] == 60
    png = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Y9ZGL8AAAAASUVORK5CYII=")
    body, ct = multipart({"idObligacion":oid,"valorPagado":"20.00","banco":"CI Banco","asunto":"CI comprobante","numeroReferencia":"CI-"+run,"fechaPago":dt.date.today().isoformat()},"ci.png",png,"comprobante","image/png")
    receipt = request("POST","/api/finanzas/pagos/transferencia",parent,body,raw=True,content_type=ct)
    analysis = request("GET",f'/api/finanzas/analisis/{receipt["idPago"]}',parent)
    assert analysis["estado"] == "NO_CONFIGURADO"
    request("GET",f'/api/finanzas/analisis/{receipt["idPago"]}',other,expect=403)
    assert next(o for o in request("GET",f'/api/finanzas/estudiante/{ids["estudiante"]}',parent) if o["idObligacion"] == oid)["saldoPendiente"] == 60
    csv = f"identificador,fecha,valor,moneda,referencia,codigo_estudiante\nCI-{run},{dt.date.today().isoformat()},20.00,USD,CI-{run},CI-STU-A\n".encode()
    body, ct = multipart({"aliasCuenta":"ci-cuenta"},"movimientos.csv",csv)
    request("POST","/api/finanzas/automatizacion/importaciones",admin,body,raw=True,content_type=ct)
    assert request("POST","/api/finanzas/automatizacion/importaciones",admin,body,raw=True,content_type=ct)["nuevos"] == 0
    movement = next(m for m in request("GET","/api/finanzas/automatizacion/movimientos",admin) if m["identificador"] == "CI-"+run)
    mid = movement["id"]; match = {"idObligacion":oid,"idPago":receipt["idPago"]}
    request("POST",f"/api/finanzas/automatizacion/movimientos/{mid}/conciliar",admin,match,expect=400)
    request("POST",f"/api/finanzas/automatizacion/movimientos/{mid}/revisar",admin,{"confirmar":True,"observaciones":"Verificación con fuente CI controlada"})
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        reconciled = list(pool.map(lambda _: request("POST",f"/api/finanzas/automatizacion/movimientos/{mid}/conciliar",admin,match),range(2)))
    assert reconciled[0]["idPago"] == reconciled[1]["idPago"]
    updated = next(o for o in request("GET",f'/api/finanzas/estudiante/{ids["estudiante"]}',parent) if o["idObligacion"] == oid)
    assert updated["totalAprobado"] == 40 and updated["saldoPendiente"] == 40
    request("GET","/api/finanzas/automatizacion/movimientos",student,expect=403)
    print("OK finanzas: beca, generación repetida, abono, comprobante, CSV, validación y conciliación única")
    trends = request("GET",f"/api/finanzas/automatizacion/tendencias?desde={month}&hasta={dt.date.today().isoformat()}",admin)
    assert any(m["mes"] == month and m["recaudado"] >= 40 for m in trends["meses"])
    assert any(p["periodo"] == "2026-2027" for p in trends["periodos"])
    job_key = "AVISOS:CI-" + run
    sql(f"INSERT INTO sagab.fin_trabajo(clave,tipo,estado,intentos) VALUES('{job_key}','AVISOS','AGOTADO',5);")
    assert any(j["clave"] == job_key and j["estado"] == "AGOTADO" for j in request("GET","/api/finanzas/automatizacion/operacion",admin))
    request("POST","/api/finanzas/automatizacion/operacion/reintentar",student,{"clave":job_key},expect=403)
    request("POST","/api/finanzas/automatizacion/operacion/reintentar",admin,{"clave":job_key})
    assert sql(f"SELECT estado||':'||intentos FROM sagab.fin_trabajo WHERE clave='{job_key}';") in ("PENDIENTE:0","RESUELTO:1")
    print("OK operación financiera: tendencias reales, estado agotado, autorización y recuperación persistida")


    session = request("POST","/api/aulas-virtuales",teacher,{"idAsignacion":ids["asignacion"],"titulo":"CI Clase "+run,"descripcion":"Clase sintética","inicio":(now+dt.timedelta(minutes=2)).isoformat(),"fin":(now+dt.timedelta(minutes=40)).isoformat()})
    cid = session["idClase"]
    request("GET",f"/api/aulas-virtuales/{cid}",other,expect=403)
    assert request("GET",f"/api/aulas-virtuales/{cid}",student)["titulo"] == session["titulo"]
    provider = request("GET","/api/aulas-virtuales/proveedor",teacher)
    assert not provider["configurado"]
    request("POST",f"/api/aulas-virtuales/{cid}/acceso",student,expect=400)
    today = dt.date.today().isoformat()
    agenda = request("GET",f"/api/calendario?desde={today}&hasta={today}",student)
    assert any(e["id"] == f"clase-virtual-{cid}" for e in agenda)
    request("POST",f"/api/aulas-virtuales/{cid}/cancelar",teacher,{"version":session["version"]})
    request("POST",f"/api/aulas-virtuales/{cid}/cancelar",teacher,{"version":session["version"]})
    print("OK aulas: acceso por curso, calendario y cancelación idempotente; proveedor externo NO VERIFICADO")
    state.update({"evaluacion":eid,"idIntento":aid,"clase":cid,"obligacion":oid,"movimiento":mid})
    STATE.write_text(json.dumps(state)); STATE.chmod(0o600)
    print("ACEPTACIÓN SAGAB 3 CORRECTA. Evidencia sintética en /tmp/sagab3-review-state.json (0600).")

if __name__ == "__main__": main()
