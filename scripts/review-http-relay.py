#!/usr/bin/env python3
"""Relay TCP loopback → Nginx sintético por Docker stdio, para hosts con bridge filtrado.
No publica DB ni cambia firewall. Solo admite el contenedor del proyecto de aceptación.
"""
import os
import argparse
import socket
import socketserver
import subprocess
import threading

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port',type=int,choices=(8088,18088),default=18088)
port=parser.parse_args().port
CONTAINER='sagab3-review-frontend-1'
label=subprocess.check_output(['docker','inspect','--format','{{index .Config.Labels "com.docker.compose.project"}}',CONTAINER],text=True).strip()
if label!='sagab3-review': raise SystemExit('Se requiere el proyecto sintético sagab3-review')
class Relay(socketserver.BaseRequestHandler):
    def handle(self):
        proc=subprocess.Popen(['docker','exec','-i',CONTAINER,'nc','127.0.0.1','8080'],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL)
        def upload():
            try:
                while data:=self.request.recv(65536):
                    proc.stdin.write(data);proc.stdin.flush()
            except (OSError,ValueError): pass
            finally:
                try:proc.stdin.close()
                except OSError:pass
        worker=threading.Thread(target=upload,daemon=True);worker.start()
        try:
            while data:=os.read(proc.stdout.fileno(),65536): self.request.sendall(data)
        except OSError: pass
        finally:
            try:self.request.shutdown(socket.SHUT_RDWR)
            except OSError:pass
            proc.terminate();proc.wait(timeout=5)
class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address=True
    daemon_threads=True
print(f'Relay sintético: http://127.0.0.1:{port} → Nginx Docker (sin puerto DB)',flush=True)
with Server(('127.0.0.1',port),Relay) as server:server.serve_forever()
