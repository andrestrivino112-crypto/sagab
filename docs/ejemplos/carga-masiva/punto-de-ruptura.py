#!/usr/bin/env python3
"""Envía cargas SOAP crecientes a la DEMOSTRACIÓN local hasta que una falle.

Uso (desde la raíz): SAGAB_CLAVE=... python3 docs/ejemplos/carga-masiva/punto-de-ruptura.py demo.admin [tamaños...]
Apunta al backend (127.0.0.1:8180): Nginx limita /api a 2 MB y 120 s a propósito.
Solo admite direcciones locales. Cada envío exitoso deja sus registros en la base.
"""
import getpass
import importlib.util
import json
import os
import re
import subprocess
import sys
import tempfile
import threading
import time
import urllib.error
import urllib.request
from pathlib import Path
from xml.sax.saxutils import escape

AQUI = Path(__file__).resolve().parent
URL = "http://127.0.0.1:8180"
TAMANOS = [1_000, 10_000, 25_000, 50_000, 100_000]
ESPERA = 1800

spec = importlib.util.spec_from_file_location("generador", AQUI / "generar-csv.py")
generador = importlib.util.module_from_spec(spec)
spec.loader.exec_module(generador)


def compose(*args):
    return subprocess.run(["sh", str(AQUI / "demo.sh"), *args], capture_output=True, text=True).stdout.strip()


def sql(consulta):
    return compose("exec", "-T", "database", "psql", "-U", "postgres", "-d", "sagab", "-tAc", consulta)


def escribir_xml(ruta, cantidad, inicio):
    with open(ruta, "w", encoding="utf-8") as xml:
        xml.write('<?xml version="1.0" encoding="UTF-8"?>\n'
                  '<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" '
                  'xmlns:m="http://bellini.edu.ec/sagab/matriculas"><s:Body><m:cargarMatriculasMasivasRequest>')
        for fila in generador.filas(cantidad, inicio):
            xml.write("<m:estudiante>")
            for campo, valor in zip(generador.CABECERA, fila):
                if campo == "documentos":
                    xml.write("".join(f"<m:documento>{d}</m:documento>" for d in valor.split("|")))
                elif valor:
                    xml.write(f"<m:{campo}>{escape(valor)}</m:{campo}>")
            xml.write("</m:estudiante>")
        xml.write("</m:cargarMatriculasMasivasRequest></s:Body></s:Envelope>")


def token(usuario, clave):
    pedido = urllib.request.Request(f"{URL}/api/auth/login", headers={"Content-Type": "application/json"},
                                    data=json.dumps({"usuario": usuario, "password": clave}).encode())
    with urllib.request.urlopen(pedido, timeout=30) as respuesta:
        return json.load(respuesta)["accessToken"]


def vigilar_memoria(parar, pico):
    while not parar.is_set():
        uso = subprocess.run(["docker", "stats", "--no-stream", "--format", "{{.MemUsage}}",
                              "sagab-csvdemo-backend-1"], capture_output=True, text=True).stdout
        medida = re.match(r"([\d.]+)(MiB|GiB)", uso)
        if medida:
            mib = float(medida[1]) * (1024 if medida[2] == "GiB" else 1)
            pico[0] = max(pico[0], mib)
        parar.wait(1)


def enviar(ruta, jwt):
    with open(ruta, "rb") as cuerpo:
        pedido = urllib.request.Request(f"{URL}/api/soap", data=cuerpo, headers={
            "Authorization": f"Bearer {jwt}", "Content-Type": "text/xml; charset=utf-8",
            "Content-Length": str(os.path.getsize(ruta))})
        try:
            with urllib.request.urlopen(pedido, timeout=ESPERA) as respuesta:
                return respuesta.status, respuesta.read(4000).decode(errors="replace")
        except urllib.error.HTTPError as e:
            return e.code, e.read(4000).decode(errors="replace")
        except OSError as e:
            return 0, f"sin respuesta: {e}"


def esperar_backend():
    for _ in range(90):
        try:
            urllib.request.urlopen(f"{URL}/api/soap/matriculas.wsdl", timeout=3)
            return True
        except OSError:
            time.sleep(2)
    return False


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    usuario = sys.argv[1]
    clave = os.environ.get("SAGAB_CLAVE") or getpass.getpass("Clave: ")
    tamanos = [int(t) for t in sys.argv[2:]] or TAMANOS
    print(f"{'estudiantes':>12} {'XML MB':>8} {'segundos':>9} {'RAM pico MB':>12} {'HTTP':>5} {'guardados':>10}  resultado")
    for cantidad in tamanos:
        if not esperar_backend():
            sys.exit("El backend no responde.")
        # Primer rango de cédulas libre, para poder repetir la prueba.
        inicio = int(sql("SELECT greatest(2000000, coalesce(max(substr(cedula,3,7)::int),0)+1) "
                         "FROM sagab.estudiante WHERE cedula ~ '^17[0-6]'"))
        if inicio + cantidad > 7_000_000:
            sys.exit("Sin cédulas de prueba libres; reinicie la base de la demostración.")
        antes = int(sql("SELECT count(*) FROM sagab.estudiante"))
        with tempfile.TemporaryDirectory() as carpeta:
            ruta = Path(carpeta) / "carga.xml"
            escribir_xml(ruta, cantidad, inicio)
            megas = ruta.stat().st_size / 1_048_576
            jwt = token(usuario, clave)
            parar, pico = threading.Event(), [0.0]
            hilo = threading.Thread(target=vigilar_memoria, args=(parar, pico))
            hilo.start()
            comienzo = time.monotonic()
            try:
                estado, cuerpo = enviar(ruta, jwt)
            finally:
                segundos = time.monotonic() - comienzo
                parar.set()
                hilo.join()
        esperar_backend()
        guardados = int(sql("SELECT count(*) FROM sagab.estudiante")) - antes
        ok = estado == 200 and guardados == cantidad
        falla = re.search(r"<faultstring[^>]*>(.*?)</faultstring>", cuerpo, re.S)
        detalle = "OK" if ok else (falla[1] if falla else cuerpo)[:160].replace("\n", " ")
        print(f"{cantidad:>12} {megas:>8.1f} {segundos:>9.1f} {pico[0]:>12.0f} {estado:>5} {guardados:>10}  {detalle}",
              flush=True)
        if not ok:
            print(f"\nPUNTO DE RUPTURA: falló con {cantidad} estudiantes. "
                  "Revise: sh docs/ejemplos/carga-masiva/demo.sh logs backend")
            return
    print("\nNo se alcanzó el punto de ruptura; pruebe tamaños mayores.")


if __name__ == "__main__":
    main()
