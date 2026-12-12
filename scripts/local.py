#!/usr/bin/env python3
"""Arranque sin credenciales preexistentes, con PostgreSQL privado y persistente."""
import argparse
import json
import socket
import os
import signal
import shutil
import subprocess
import sys
import time
import urllib.request
import webbrowser
from local_ai import configure
from support import ROOT, postgres, database, run, stop, frontend, simulador

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--academico', action='store_true', help='Permitir CRUD Cliente sin sesión, solo en loopback')
parser.add_argument('--port', type=int, default=8086, help='Puerto del frontend')
parser.add_argument('--backend-port', type=int, default=int(os.getenv('NAVI_BACKEND_PORT', '8087')))
parser.add_argument('--simulador-port', type=int, default=int(os.getenv('NAVI_SIMULADOR_PORT', '8088')), help='Puerto del sistema externo simulado (SOAP)')
parser.add_argument('--backend-only', action='store_true', help='Iniciar solo API, PostgreSQL y Ollama')
parser.add_argument('--stop-db', action='store_true')
parser.add_argument('--open', action='store_true', help='Abrir el inicio de sesión en el navegador')
args = parser.parse_args()
runtime = ROOT / '.runtime'
if args.stop_db:
    run(['pg_ctl', '-D', str(runtime / 'postgres/data'), '-m', 'fast', '-w', 'stop'])
    sys.exit(0)
if not (1 <= args.port <= 65535 and 1 <= args.backend_port <= 65535 and 1 <= args.simulador_port <= 65535):
    parser.error('Puerto fuera de rango')
if not args.backend_only and len({args.port, args.backend_port, args.simulador_port}) < 3:
    parser.error('Frontend, backend y simulador necesitan puertos distintos')
public_port = args.backend_port if args.backend_only else args.port
if not args.backend_only:
    run([sys.executable, str(ROOT / 'frontend/build.py')])
# Un segundo arranque abre la instancia existente y evita competir por el puerto.
try:
    with urllib.request.urlopen(f'http://127.0.0.1:{public_port}/api/estado', timeout=1) as response:
        state = json.load(response)
        independent = response.headers.get('X-Navi-Frontend') == 'independent'
    if not args.backend_only and not independent:
        sys.exit('Hay una versión anterior en ese puerto. Detén esa instancia antes de iniciar el frontend separado.')
    if set(state) == {'conectado', 'modo'} and state['modo'] in ('normal', 'academico'):
        expected_mode = 'academico' if args.academico else 'normal'
        if state['modo'] != expected_mode:
            sys.exit('NAVI ya está activo en otro modo. Deténgalo con Ctrl+C antes de cambiar de perfil.')
        print(f'NAVI ya está activo: http://127.0.0.1:{public_port}', flush=True)
        if args.open:
            webbrowser.open(f'http://127.0.0.1:{public_port}')
        sys.exit(0)
except (OSError, ValueError):
    pass
for port in ({args.backend_port} if args.backend_only else {args.port, args.backend_port, args.simulador_port}):
    with socket.socket() as probe:
        if probe.connect_ex(('127.0.0.1', port)) == 0:
            sys.exit(f'El puerto {port} está ocupado. Use --port o --backend-port con otro puerto.')
env = database(postgres(runtime / 'postgres', int(os.getenv('NAVI_PG_PORT', '55439'))), 'navi_wired')
configure(env)
run([str(ROOT / 'mvnw'), '-q', '-DskipTests', 'package'])
env.update(DEBUG='false', SERVER_ADDRESS='127.0.0.1', SERVER_PORT=str(args.backend_port), SPRING_PROFILES_ACTIVE='academico' if args.academico else 'dev')
print(f'Backend API: http://127.0.0.1:{args.backend_port} · modo {env["SPRING_PROFILES_ACTIVE"]}', flush=True)
print('PostgreSQL privado en .runtime/. Ctrl+C detiene frontend, simulador y backend; los datos permanecen.', flush=True)
artifact = runtime / f'app-{os.getpid()}.jar'
shutil.copy2(ROOT / 'backend/target/navi-wired-1.0.0.jar', artifact)
process = subprocess.Popen(['java', '-jar', str(artifact)], cwd=ROOT, env=env)
web_process = None
sim_process = None
stopping = False

def shutdown():
    stop(sim_process)
    stop(web_process)
    stop(process)

def request_shutdown(*_):
    global stopping
    stopping = True

signal.signal(signal.SIGTERM, request_shutdown)
signal.signal(signal.SIGINT, request_shutdown)
try:
    for _ in range(120):
        if stopping:
            sys.exit(0)
        if process.poll() is not None:
            sys.exit('El backend no pudo arrancar. Revisa el error anterior.')
        try:
            with urllib.request.urlopen(f'http://127.0.0.1:{args.backend_port}/api/estado', timeout=1):
                break
        except OSError:
            time.sleep(.25)
    else:
        sys.exit('El backend no respondió durante el arranque.')
    if not args.backend_only:
        web_process = frontend(args.backend_port, args.port, runtime / 'frontend.log')
        sim_process = simulador(args.backend_port, args.simulador_port, runtime / 'simulador.log')
        print(f'Sistema externo simulado (SOAP): http://127.0.0.1:{args.simulador_port}', flush=True)
    print(f'NAVI WIRED: http://127.0.0.1:{public_port}', flush=True)
    if args.open:
        webbrowser.open(f'http://127.0.0.1:{public_port}')
    while not stopping and process.poll() is None and (web_process is None or web_process.poll() is None):
        time.sleep(.25)
    result = 0 if stopping else (process.returncode if process.poll() is not None else web_process.returncode)
finally:
    shutdown()
    artifact.unlink(missing_ok=True)
sys.exit(result or 0)
