#!/usr/bin/env python3
"""Comparte NAVI mediante un Quick Tunnel HTTPS sin cambiar el acceso local."""
import argparse
import json
import os
from pathlib import Path
import re
import shutil
import signal
import socket
import subprocess
import sys
import time
from urllib.request import urlopen
from support import ROOT, stop

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port', type=int, default=8089, help='Puerto local reservado al túnel')
parser.add_argument('--backend-port', type=int, default=8087)
parser.add_argument('--stop', action='store_true', help='Detener únicamente el enlace compartido')
args = parser.parse_args()
runtime = ROOT / '.runtime'
runtime.mkdir(exist_ok=True)
pidfile = runtime / 'share.pid'
urlfile = runtime / 'share-url.txt'

def active_pid():
    try:
        pid = int(pidfile.read_text())
        proc = Path('/proc') / str(pid)
        command = (proc / 'cmdline').read_bytes().split(b'\0')
        if b'scripts/share.py' in command and (proc / 'cwd').resolve() == ROOT:
            return pid
    except (OSError, ValueError):
        pass
    return None

existing = active_pid()
if args.stop:
    if existing:
        os.kill(existing, signal.SIGTERM)
        print('Deteniendo el enlace público. NAVI local seguirá encendido.', flush=True)
    else:
        print('No hay un enlace público activo.')
    sys.exit(0)
if existing:
    print('El enlace compartido ya está activo:', urlfile.read_text().strip() if urlfile.exists() else 'iniciando…')
    sys.exit(0)
cloudflared = shutil.which('cloudflared')
if not cloudflared:
    sys.exit('Falta cloudflared en PATH.')
if not 1 <= args.port <= 65535 or not 1 <= args.backend_port <= 65535 or args.port == args.backend_port:
    parser.error('Indique dos puertos distintos entre 1 y 65535')
with socket.socket() as probe:
    if probe.connect_ex(('127.0.0.1', args.port)) == 0:
        sys.exit(f'El puerto {args.port} está ocupado; usa --port con otro puerto.')
try:
    with urlopen(f'http://127.0.0.1:{args.backend_port}/api/estado', timeout=5) as response:
        if json.load(response).get('modo') != 'normal':
            sys.exit('Para compartir, inicia NAVI en modo normal, con sesión obligatoria.')
except OSError:
    sys.exit('Primero inicia NAVI: python3 scripts/local.py --open')

stopping = False
def request_stop(*_):
    global stopping
    stopping = True

signal.signal(signal.SIGTERM, request_stop)
signal.signal(signal.SIGINT, request_stop)
pidfile.write_text(str(os.getpid()))
tunnel = gateway = None
logfile = runtime / 'cloudflare.log'
try:
    with logfile.open('w') as log:
        tunnel = subprocess.Popen([cloudflared, 'tunnel', '--no-autoupdate', '--protocol', 'http2',
                                   '--url', f'http://127.0.0.1:{args.port}',
                                   '--http-host-header', f'127.0.0.1:{args.port}'],
                                  cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
    print('Creando enlace HTTPS de Cloudflare…', flush=True)
    url = None
    for _ in range(240):
        if stopping:
            sys.exit(0)
        if tunnel.poll() is not None:
            sys.exit('Cloudflare no pudo iniciar. Revisa .runtime/cloudflare.log')
        match = re.search(r'https://[a-z0-9-]+\.trycloudflare\.com', logfile.read_text())
        if match:
            url = match.group(0)
            break
        time.sleep(.25)
    if not url:
        sys.exit('Cloudflare no devolvió el enlace. Revisa .runtime/cloudflare.log')
    with (runtime / 'share-frontend.log').open('a') as log:
        gateway = subprocess.Popen([sys.executable, str(ROOT / 'frontend/server.py'),
                                    '--port', str(args.port), '--backend', f'http://127.0.0.1:{args.backend_port}',
                                    '--public-origin', url], cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
    for _ in range(100):
        if stopping:
            sys.exit(0)
        if gateway.poll() is not None:
            sys.exit('El acceso compartido no pudo iniciar. Revisa .runtime/share-frontend.log')
        try:
            with urlopen(f'http://127.0.0.1:{args.port}/api/estado', timeout=1):
                break
        except OSError:
            time.sleep(.2)
    else:
        sys.exit('El acceso compartido no respondió.')
    urlfile.write_text(url + '\n')
    print('ENLACE PARA COMPARTIR: ' + url, flush=True)
    print('Cada persona puede crear su cuenta. Mantén este equipo y NAVI encendidos.', flush=True)
    print('Ctrl+C o python3 scripts/share.py --stop cierran solo el enlace público.', flush=True)
    while not stopping and tunnel.poll() is None and gateway.poll() is None:
        time.sleep(.25)
finally:
    stop(tunnel)
    stop(gateway)
    if pidfile.exists() and pidfile.read_text().strip() == str(os.getpid()):
        pidfile.unlink()
