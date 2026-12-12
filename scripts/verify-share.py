#!/usr/bin/env python3
"""Comprueba el proxy HTTPS de Cloudflare sin usar cuentas de la base personal."""
import http.client
from http.cookies import SimpleCookie
import json
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path
from support import ROOT, postgres, database, app, stop, free_port
from cedula_prueba import SOAP_HEADERS, solicitud_cedula, datos_reto

out = ROOT / 'docs/evidencias'
checks = []
origin = 'https://navi-preview.example'

with tempfile.TemporaryDirectory(prefix='navi-share-') as temporary:
    folder = Path(temporary)
    pg = postgres(folder / 'pg')
    backend = gateway = None
    try:
        env = database(pg, 'navi_share')
        shutil.copy2(ROOT / 'backend/target/navi-wired-1.0.0.jar', folder / 'app.jar')
        env['NAVI_APP_JAR'] = str(folder / 'app.jar')
        api_port, web_port = free_port(), free_port()
        backend = app(env, api_port, out / 'share-test.log')
        with (out / 'share-test.log').open('a') as log:
            gateway = subprocess.Popen([sys.executable, str(ROOT / 'frontend/server.py'), '--port', str(web_port),
                                        '--backend', f'http://127.0.0.1:{api_port}', '--public-origin', origin],
                                       cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
        cookie = csrf = ''
        def request(method, path, data=None, expected=200, extra=None, token=True):
            global cookie, csrf
            headers = {'Origin': origin, 'Cookie': cookie}
            if token: headers['X-CSRF-Token'] = csrf
            body = None
            if data is not None:
                body = data if isinstance(data, bytes) else json.dumps(data).encode()
                headers['Content-Type'] = 'application/json'
            headers.update(extra or {})
            connection = http.client.HTTPConnection('127.0.0.1', web_port, timeout=10)
            try:
                connection.request(method, path, body=body, headers=headers)
                response = connection.getresponse()
                payload = response.read()
                assert response.status == expected, f'{method} {path}: {response.status}, esperaba {expected}'
                result_headers = dict((key.lower(),value) for key,value in response.getheaders())
                if 'set-cookie' in result_headers:
                    jar = SimpleCookie(result_headers['set-cookie'])
                    cookie = 'JSESSIONID=' + jar['JSESSIONID'].value
                    assert jar['JSESSIONID']['secure'] and jar['JSESSIONID']['httponly']
                    assert jar['JSESSIONID']['samesite'].lower() == 'strict'
                value = json.loads(payload) if payload and 'application/json' in result_headers.get('content-type','') else None
                if value and isinstance(value,dict) and 'csrf' in value: csrf = value['csrf']
                checks.append({'metodo': method, 'ruta': path, 'estado': response.status, 'origen': headers['Origin']})
                return payload if path == '/api/soap/cedula' else value
            finally:
                connection.close()
        for _ in range(100):
            try:
                request('GET','/api/estado')
                break
            except ConnectionRefusedError:
                if gateway.poll() is not None: raise RuntimeError('El proxy no arrancó')
                time.sleep(.1)
        request('GET','/')
        session = request('GET','/api/auth/sesion')
        assert session['usuario'] is None
        xml = request('POST', '/api/soap/cedula', solicitud_cedula(), extra=SOAP_HEADERS)
        request('POST','/api/auth/registro',{'alias':'preview_lain','correo':'preview_lain@test.local','password':'Clave-preview-2026', **datos_reto(xml)},201)
        request('PUT','/api/auth/perfil',{'descripcion':'Perfil a través de HTTPS'})
        request('GET','/api/publicaciones')
        request('PUT','/api/auth/perfil',{'descripcion':'No debe guardarse'},403,extra={'Origin':'https://ajeno.example'})
        request('PUT','/api/auth/perfil',{'descripcion':'No debe guardarse'},403,token=False)
        request('PUT','/api/auth/perfil',{'descripcion':'No debe guardarse'},403,extra={'Origin':'https://ajeno.example','X-Forwarded-Host':'navi-preview.example','X-Forwarded-Proto':'https'})
        request('GET','/',expected=421,extra={'Host':'host-ajeno.example'})
        request('GET','/.runtime/postgres/connection.json',expected=404)
        request('GET','/server.py',expected=404)
        connection = http.client.HTTPConnection('127.0.0.1', web_port, timeout=10)
        connection.putrequest('GET','/api/estado')
        connection.putheader('Origin',origin)
        connection.putheader('Origin','https://ajeno.example')
        connection.endheaders()
        response = connection.getresponse()
        assert response.status == 403
        response.read(); connection.close()
        request('POST','/api/auth/logout',expected=204)
        assert request('GET','/api/auth/sesion')['usuario'] is None
        report = {'resultado':'APROBADO','comprobaciones':checks,'cookies':'Secure, HttpOnly y SameSite=Strict',
                  'origenDuplicado':'Rechazado con 403','base':'PostgreSQL desechable; no modifica cuentas personales',
                  'alcance':'Proxy local simulando el salto de HTTPS; el túnel público se comprueba por separado'}
        (out / 'share-results.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
        print('APROBADO: acceso, CSRF, cookies HTTPS, orígenes, archivos privados y logout por el proxy público.',flush=True)
    finally:
        stop(gateway); stop(backend)
        subprocess.run(['pg_ctl','-D',str(folder / 'pg/data'),'-m','fast','-w','stop'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
