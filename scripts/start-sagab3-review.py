#!/usr/bin/env python3
"""Arranca solo el proyecto Docker sintético sagab3-review; secretos efímeros fuera de Git."""
from pathlib import Path
import os
import secrets
import subprocess
import time
import urllib.error
import urllib.request

ROOT=Path(__file__).resolve().parents[1]
ENVFILE=Path('/tmp/sagab3-review.env')
if not ENVFILE.exists():
    values={key:secrets.token_urlsafe(48) for key in ('SAGAB_POSTGRES_PASSWORD','SAGAB_DB_PASSWORD','SAGAB_DB_MIGRATOR_PASSWORD','SAGAB_JWT_SECRET','SAGAB_DOWNLOAD_SIGNING_SECRET')}
    values.update(SAGAB_INCLUDE_LEGACY_CATALOG='false',SAGAB_INVITATION_DELIVERY='ADMIN_LINK',SAGAB_INSTITUTION_NAME='CI SAGAB',SAGAB_STUDENT_EMAIL_DOMAIN='synthetic.invalid',SAGAB_CORS='http://localhost:8088,http://127.0.0.1:8088,http://127.0.0.1:18088,http://127.0.0.1:5173')
    fd=os.open(ENVFILE,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
    with os.fdopen(fd,'w') as file:
        file.write(''.join(f'{key}={value}\n' for key,value in values.items()))
compose=['docker','compose','-p','sagab3-review','--env-file',str(ENVFILE)]
subprocess.run(compose+['config','--quiet'],cwd=ROOT,check=True)
subprocess.run(compose+['run','--rm','migration'],cwd=ROOT,check=True)
subprocess.run(compose+['build','backend','frontend'],cwd=ROOT,check=True)
subprocess.run(compose+['up','-d','--no-deps','backend','frontend'],cwd=ROOT,check=True)
for attempt in range(90):
    ready=subprocess.run(['docker','exec','sagab3-review-backend-1','curl','--fail','--silent','--max-time','2','http://127.0.0.1:9090/actuator/health/readiness'],capture_output=True)
    if ready.returncode==0:
        print('SAGAB sintético listo internamente; DB sin puerto público.')
        try:
            with urllib.request.urlopen('http://127.0.0.1:8088/healthz',timeout=3): pass
            print('Web disponible en http://127.0.0.1:8088')
        except (urllib.error.URLError,TimeoutError,OSError):
            print('El host filtra el bridge Docker. Use scripts/review-http-relay.py y SAGAB_REVIEW_URL=http://127.0.0.1:18088 para aceptación.')
        break
    time.sleep(1)
else: raise SystemExit('Arranque NO VERIFICADO: consulte docker compose logs backend frontend.')
