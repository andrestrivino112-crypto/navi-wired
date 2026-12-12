"""Utilidades locales. No se conectan al PostgreSQL del sistema."""
import json
import os
from pathlib import Path
import secrets
import shlex
import socket
import subprocess
import time
import urllib.request

ROOT = Path(__file__).resolve().parents[1]


def run(args, **kwargs):
    return subprocess.run(args, check=True, cwd=ROOT, **kwargs)


def free_port():
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        return sock.getsockname()[1]


def postgres(folder, port=None):
    folder = Path(folder)
    folder.mkdir(mode=0o700, parents=True, exist_ok=True)
    folder.chmod(0o700)
    config = folder / 'connection.json'
    if config.exists():
        settings = json.loads(config.read_text())
    else:
        settings = {'port': port or free_port(), 'password': secrets.token_urlsafe(32)}
        config.write_text(json.dumps(settings))
        config.chmod(0o600)
    env = os.environ.copy()
    env.update(PGHOST='127.0.0.1', PGPORT=str(settings['port']), PGUSER='navi', PGPASSWORD=settings['password'])
    data = folder / 'data'
    if not data.exists():
        pwfile = folder / '.init-password'
        pwfile.write_text(settings['password'] + '\n')
        pwfile.chmod(0o600)
        try:
            run(['initdb', '-D', str(data), '-U', 'navi', '--auth=scram-sha-256', '--encoding=UTF8', '--locale=C.UTF-8', '--pwfile=' + str(pwfile)], stdout=subprocess.DEVNULL)
        finally:
            pwfile.unlink(missing_ok=True)
    running = subprocess.run(['pg_ctl', '-D', str(data), 'status'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0
    if not running:
        run(['pg_ctl', '-D', str(data), '-l', str(folder / 'postgres.log'), '-o', f'-h 127.0.0.1 -p {settings["port"]} -k {shlex.quote(str(folder))}', '-w', '-t', '20', 'start'], stdout=subprocess.DEVNULL)
    return env


def database(env, name):
    # El nombre lo fija el ejecutor, nunca proviene de una petición HTTP.
    existing = subprocess.check_output(['psql', '-d', 'postgres', '-Atc', 'SELECT datname FROM pg_database'], env=env, text=True).splitlines()
    if name not in existing:
        run(['createdb', name], env=env, stdout=subprocess.DEVNULL)
    return {**env, 'DB_URL': f'jdbc:postgresql://127.0.0.1:{env["PGPORT"]}/{name}', 'DB_USER': 'navi', 'DB_PASSWORD': env['PGPASSWORD']}


def app(env, port, log, academic=False, provider='rules', ollama_url='http://127.0.0.1:1', ollama_model='unavailable-test-model'):
    app_env = {**env, 'NAVI_SEMILLA': env.get('NAVI_SEMILLA', 'ninguna'), 'DEBUG': 'false', 'SERVER_ADDRESS': '127.0.0.1', 'SERVER_PORT': str(port), 'SPRING_PROFILES_ACTIVE': 'academico' if academic else 'dev', 'CHAT_PROVIDER': provider, 'OLLAMA_URL': ollama_url, 'OLLAMA_MODEL': ollama_model}
    output = open(log, 'a')
    jar = env.get('NAVI_APP_JAR', str(ROOT / 'backend/target/navi-wired-1.0.0.jar'))
    process = subprocess.Popen(['java', '-jar', jar], env=app_env, cwd=ROOT, stdout=output, stderr=subprocess.STDOUT)
    output.close()
    for _ in range(120):
        if process.poll() is not None:
            raise RuntimeError(f'La aplicación se detuvo. Revisa {log}')
        try:
            with urllib.request.urlopen(f'http://127.0.0.1:{port}/api/estado', timeout=1) as response:
                if response.status == 200:
                    return process
        except (OSError, TimeoutError):
            time.sleep(.25)
    stop(process)
    raise RuntimeError(f'No arrancó la aplicación. Revisa {log}')


def stop(process):
    if process and process.poll() is None:
        process.terminate()
        try:
            process.wait(timeout=12)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()


def frontend(backend_port, port, log):
    """Proceso estático independiente con proxy al backend de una prueba/local."""
    import sys
    with open(log, 'a') as output:
        process = subprocess.Popen([sys.executable, str(ROOT / 'frontend/server.py'),
                                    '--port', str(port), '--backend', f'http://127.0.0.1:{backend_port}'],
                                   cwd=ROOT, stdout=output, stderr=subprocess.STDOUT)
    for _ in range(80):
        if process.poll() is not None:
            raise RuntimeError(f'El frontend se detuvo. Revisa {log}')
        try:
            with urllib.request.urlopen(f'http://127.0.0.1:{port}/', timeout=1) as response:
                if response.status == 200:
                    return process
        except OSError:
            time.sleep(.1)
    stop(process)
    raise RuntimeError(f'No arrancó el frontend. Revisa {log}')


def simulador(backend_port, port, log):
    """Sistema externo simulado: otra aplicación, con su propio puerto, que solo habla SOAP con el backend."""
    import sys
    with open(log, 'a') as output:
        process = subprocess.Popen([sys.executable, str(ROOT / 'simulador/server.py'),
                                    '--port', str(port), '--backend', f'http://127.0.0.1:{backend_port}'],
                                   cwd=ROOT, stdout=output, stderr=subprocess.STDOUT)
    for _ in range(80):
        if process.poll() is not None:
            raise RuntimeError(f'El simulador se detuvo. Revisa {log}')
        try:
            with urllib.request.urlopen(f'http://127.0.0.1:{port}/', timeout=1) as response:
                if response.status == 200:
                    return process
        except OSError:
            time.sleep(.1)
    stop(process)
    raise RuntimeError(f'No arrancó el simulador. Revisa {log}')


def frontend_dev(backend_port, port, log):
    """Vite real para comprobar React StrictMode y el proxy durante desarrollo."""
    dev_env = {**os.environ, 'NAVI_API_URL': f'http://127.0.0.1:{backend_port}'}
    with open(log, 'a') as output:
        process = subprocess.Popen(['node', str(ROOT / 'frontend/node_modules/vite/bin/vite.js'),
                                    '--host', '127.0.0.1', '--port', str(port), '--strictPort'],
                                   cwd=ROOT / 'frontend', env=dev_env, stdout=output, stderr=subprocess.STDOUT)
    for _ in range(100):
        if process.poll() is not None:
            raise RuntimeError(f'Vite se detuvo. Revisa {log}')
        try:
            with urllib.request.urlopen(f'http://127.0.0.1:{port}/', timeout=1) as response:
                if response.status == 200:
                    return process
        except OSError:
            time.sleep(.15)
    stop(process)
    raise RuntimeError(f'Vite no arrancó. Revisa {log}')
