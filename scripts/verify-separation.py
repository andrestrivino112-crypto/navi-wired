#!/usr/bin/env python3
"""Frontend/API en procesos separados: sesión, origen, archivos y fallos del proxy."""
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
import uuid
import urllib.error
import urllib.request
import zipfile
from support import ROOT, postgres, database, app, frontend, stop, free_port
from verify import Client, check

evidence = ROOT / 'docs/evidencias'
checks = []


def ok(description):
    checks.append(description)
    print('OK ' + description, flush=True)


def fetch(base, path, expected=200, method='GET', data=None, headers=None, opener=None):
    request = urllib.request.Request(base + path, data=data, headers=headers or {}, method=method)
    try:
        open_request = opener.open if opener else urllib.request.urlopen
        response = open_request(request, timeout=10)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        body = response.read()
        check(response.status == expected, f'{method} {path}: {response.status}, esperaba {expected}')
        return body, response.headers


with tempfile.TemporaryDirectory(prefix='navi-separated-') as temporary:
    folder = Path(temporary)
    env = database(postgres(folder / 'pg'), 'navi_separation')
    jar = ROOT / 'backend/target/navi-wired-1.0.0.jar'
    shutil.copy2(jar, folder / 'app.jar')
    env['NAVI_APP_JAR'] = str(folder / 'app.jar')
    backend_port, web_port = free_port(), free_port()
    base, api = f'http://127.0.0.1:{web_port}', f'http://127.0.0.1:{backend_port}'
    backend = web = None
    probe = ROOT / f'frontend/dist/assets/separation-probe-{uuid.uuid4().hex}.js'
    probe_path = '/assets/' + probe.name
    try:
        log = evidence / 'separation.log'
        log.write_text('')
        backend = app(env, backend_port, log)
        web = frontend(backend_port, web_port, log)
        with zipfile.ZipFile(jar) as archive:
            check(not any(name.startswith('BOOT-INF/classes/static/') for name in archive.namelist()), 'El JAR no debe contener frontend')
        fetch(api, '/', 404)
        html, headers = fetch(base, '/')
        check(b'NAVI WIRED' in html and headers['X-Navi-Frontend'] == 'independent' and headers['X-Navi-UI'] == 'react', 'React servido por proceso independiente')
        check("media-src 'self' blob:" in headers['Content-Security-Policy'], 'CSP conserva multimedia privada')
        ok('JAR sin frontend; API no sirve HTML; servidor independiente entrega la interfaz con CSP')
        for path in ['/server.py', '/build.py', '/README.md', '/src/main.jsx', '/js/', '/assets/', '/%2e%2e/backend/pom.xml']:
            fetch(base, path, 404)
        fetch(base, '/', 421, headers={'Host': f'host-ajeno.test:{web_port}'})
        fetch(base, '/index.html', 405, method='POST', data=b'x')
        ok('No expone código del servidor, directorios ni rutas externas; valida Host y métodos')
        client = Client(web_port)
        client.register('separada')
        body = json.dumps({'alias': 'separada', 'descripcion': 'Perfil actualizado mediante proxy.'}).encode()
        common = {'Content-Type': 'application/json', 'X-CSRF-Token': client.csrf, 'Origin': base}
        fetch(base, '/api/auth/perfil', 200, method='PUT', data=body, headers=common, opener=client.opener)
        fetch(base, '/api/auth/perfil', 403, method='PUT', data=body,
              headers={**common, 'Origin': 'http://origen-ajeno.test'}, opener=client.opener)
        fetch(base, '/api/auth/perfil', 403, method='PUT', data=body,
              headers={k: v for k, v in common.items() if k != 'X-CSRF-Token'}, opener=client.opener)
        ok('Cookie/CSRF y PUT funcionan por proxy; origen ajeno y token ausente siguen rechazados')
        direct, _ = fetch(api, '/api/auth/sesion', opener=client.opener)
        check(json.loads(direct)['usuario']['descripcion'] == 'Perfil actualizado mediante proxy.', 'API directa comparte PostgreSQL y sesión')
        ok('Postman puede usar la API directa y observar el mismo cambio persistido')
        # El archivo es exclusivo de esta prueba y se elimina en finally.
        with probe.open('x') as file:
            file.write('// primera revisión\n')
        check(fetch(base, probe_path)[0] == probe.read_bytes(), 'Primera revisión visible')
        probe.write_text('// segunda revisión sin compilar Java\n')
        check(fetch(base, probe_path)[0] == probe.read_bytes(), 'Segunda revisión visible')
        check(backend.poll() is None, 'Backend sigue activo sin reconstruir')
        ok('Cambios del frontend visibles sin compilar ni reiniciar Java')
        stop(backend)
        fetch(base, '/')
        failure, _ = fetch(base, '/api/estado', 502)
        check('backend' in json.loads(failure)['mensaje'], 'Error de backend legible')
        check(web.poll() is None, 'Frontend conserva su proceso')
        backend = app(env, backend_port, log)
        fetch(base, '/api/estado')
        ok('Frontend sigue disponible si cae la API; devuelve 502 y recupera conexión al reiniciarla')
        (evidence / 'separation-results.json').write_text(json.dumps({
            'resultado': 'APROBADO', 'comprobaciones': checks,
            'procesos': 'Servidor Python frontend + Spring Boot backend, puertos distintos',
            'base': 'PostgreSQL temporal separado de desarrollo'
        }, ensure_ascii=False, indent=2) + '\n')
    finally:
        probe.unlink(missing_ok=True)
        stop(web)
        stop(backend)
        subprocess.run(['pg_ctl', '-D', str(folder / 'pg/data'), '-m', 'fast', '-w', 'stop'],
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
