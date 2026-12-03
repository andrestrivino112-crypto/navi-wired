#!/usr/bin/env python3
"""Pruebas reales: Maven, PostgreSQL aislado, HTTP, reinicio y errores del taller."""
import struct
import zlib
import http.cookiejar
import json
import os
import shutil
from pathlib import Path
import subprocess
import tempfile
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from support import ROOT, postgres, database, app, stop, run, free_port
from cedula_prueba import NS, SOAP_HEADERS, solicitud_cedula, datos_reto

EVIDENCE = ROOT / 'docs/evidencias'
EVIDENCE.mkdir(parents=True, exist_ok=True)
results = []


def check(condition, description):
    if not condition:
        raise AssertionError(description)


class Client:
    def __init__(self, port):
        self.base = f'http://127.0.0.1:{port}'
        self.cookies = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cookies))
        self.csrf = ''
        self.timeout = 25

    def request(self, method, path, data=None, expected=200, name='', content_type='application/json', csrf=True):
        headers = {'Accept': 'application/json'}
        raw = None
        if data is not None:
            raw = data if isinstance(data, bytes) else json.dumps(data, ensure_ascii=False).encode()
            headers['Content-Type'] = content_type
            if path == '/api/soap/cedula':
                headers.update(SOAP_HEADERS)
        if method not in ('GET', 'HEAD') and csrf:
            headers['X-CSRF-Token'] = self.csrf
        req = urllib.request.Request(self.base + path, raw, headers, method=method)
        try:
            response = self.opener.open(req, timeout=self.timeout)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            body = response.read()
            value = json.loads(body) if body and 'application/json' in response.headers.get('Content-Type', '') else None
            status = response.status
            check(status == expected, f'{name}: {method} {path}: esperaba {expected}, recibió {status}: {value}')
            if status >= 400:
                check(isinstance(value, dict) and 'mensaje' in value, name + ': error JSON con mensaje')
            record = {'prueba': name, 'metodo': method, 'ruta': path, 'esperado': expected, 'recibido': status}
            if path.startswith('/api/clientes'):
                record['cuerpo'] = value
                record['X-Total-Clientes'] = response.headers.get('X-Total-Clientes')
            results.append(record)
            print(f'  OK {name}: {status}', flush=True)
            return value, response.headers, body

    def session(self):
        data, headers, _ = self.request('GET', '/api/auth/sesion', name='Consultar sesión')
        self.csrf = data['csrf']
        return data, headers

    def register(self, alias):
        self.session()
        old = self.cookie()
        _, _, xml = self.request('POST', '/api/soap/cedula', solicitud_cedula(), name='Validar cédula por SOAP')
        data, headers, _ = self.request('POST', '/api/auth/registro', {'alias': alias, 'correo': alias + '@test.local', 'password': 'Clave-segura-2026', **datos_reto(xml)}, 201, 'Registro de ' + alias)
        self.csrf = data['csrf']
        check(self.cookie() != old, 'El registro debe renovar el id de sesión')
        check(not any('hash' in key.lower() or 'password' in key.lower() for key in data['usuario']), 'No exponer hashes ni contraseñas')
        return data['usuario']

    def cookie(self):
        return next((cookie.value for cookie in self.cookies if cookie.name == 'JSESSIONID'), '')


def comprobar_verificacion_registro(port):
    titular, otra = Client(port), Client(port)
    ruta = '/api/soap/cedula'
    _, _, contrato = titular.request('GET', ruta + '.wsdl', name='Contrato SOAP público')
    direccion = ET.fromstring(contrato).find('.//{http://schemas.xmlsoap.org/wsdl/soap/}address')
    check(direccion.attrib['location'] == titular.base + ruta, 'El WSDL apunta al servicio activo')
    titular.session()
    otra.session()
    titular.request('POST', ruta, solicitud_cedula(), 403, 'SOAP exige CSRF', csrf=False)
    cuenta = {'alias': 'pendiente', 'correo': 'pendiente@test.local', 'password': 'Clave-prueba-2026'}
    alta = '/api/auth/registro'
    titular.request('POST', alta, cuenta, 400, 'Registro directo sin verificación rechazado')
    _, _, xml = titular.request('POST', ruta, solicitud_cedula('0100000008'), name='SOAP rechaza un verificador incorrecto')
    fallo = ET.fromstring(xml)
    check(fallo.findtext(f'.//{{{NS}}}valida') == 'false' and fallo.find(f'.//{{{NS}}}retoId') is None,
          'Una cédula inválida no genera un reto')
    _, _, xml = titular.request('POST', ruta, solicitud_cedula(), name='SOAP emite el reto')
    datos = {**cuenta, **datos_reto(xml)}
    otra.request('POST', alta, datos, 400, 'Otra sesión no puede usar el reto')
    titular.request('POST', alta, {**datos, 'respuesta': '99'}, 400, 'Respuesta incorrecta rechazada')
    titular.request('POST', alta, datos, 400, 'El reto usado no admite un segundo intento')
    check(titular.session()[0]['usuario'] is None, 'Los intentos rechazados conservan la sesión anónima')


def main():
    processes = []
    for name in ('academico.log', 'normal.log'):
        (EVIDENCE / name).write_text('')
    with tempfile.TemporaryDirectory(prefix='navi-test-') as temporary:
        folder = Path(temporary)
        pg_env = postgres(folder / 'pg')
        try:
            junit = database(pg_env, 'navi_junit')
            run(['psql', '-d', 'navi_junit', '-v', 'ON_ERROR_STOP=1', '-f', str(ROOT / 'backend/src/main/resources/schema.sql')], env=pg_env, stdout=subprocess.DEVNULL)
            junit.update(TEST_DB_URL=junit['DB_URL'], TEST_DB_USER=junit['DB_USER'], TEST_DB_PASSWORD=junit['DB_PASSWORD'])
            print('Ejecutando ./mvnw clean verify con PostgreSQL real…', flush=True)
            with open(EVIDENCE / 'maven-verify.log', 'w') as log:
                run([str(ROOT / 'mvnw'), '--batch-mode', 'clean', 'verify'], env=junit, stdout=log, stderr=subprocess.STDOUT)
            shutil.copy2(ROOT / 'backend/target/navi-wired-1.0.0.jar', folder / 'app.jar')
            pg_env['NAVI_APP_JAR'] = str(folder / 'app.jar')

            academic_env = database(pg_env, 'navi_academico')
            academic_port = free_port()
            academic = app(academic_env, academic_port, EVIDENCE / 'academico.log', academic=True)
            processes.append(academic)
            c = Client(academic_port)
            a, headers, _ = c.request('GET', '/api/clientes', name='01 · GET inicial')
            check(a == [] and headers['X-Total-Clientes'] == '0', 'Prueba 1 exige tabla vacía')
            maria = {'nombre': 'María', 'apellido': 'Pérez', 'correo': 'Maria@Mail.com', 'telefono': '0991112233'}
            m, _, _ = c.request('POST', '/api/clientes', maria, 201, '02 · Crear María')
            check(m['correo'] == 'maria@mail.com', 'Normalizar correo')
            carlos = {'nombre': 'Carlos', 'apellido': 'Loor', 'correo': 'carlos@mail.com'}
            ca, _, _ = c.request('POST', '/api/clientes', carlos, 201, '03 · Crear Carlos sin teléfono')
            check(ca['telefono'] == '', 'Teléfono ausente es cadena vacía')
            both, h, _ = c.request('GET', '/api/clientes', name='04 · Listar dos')
            check(len(both) == 2 and h['X-Total-Clientes'] == '2', 'Contador 2')
            with open(EVIDENCE / 'sql-despues-crear.txt', 'w') as output:
                run(['psql', '-d', 'navi_academico', '-c', 'SELECT * FROM cliente ORDER BY id;'], env=pg_env, stdout=output)
            one, _, _ = c.request('GET', f'/api/clientes/{m["id"]}', name='05 · Consultar María')
            check(one == m, 'Detalle de María')
            changes = {**maria, 'nombre': 'María José', 'telefono': '0987654321'}
            updated, _, _ = c.request('PUT', f'/api/clientes/{m["id"]}', changes, name='06 · Actualizar María y conservar correo')
            check(updated['nombre'] == 'María José' and updated['telefono'] == '0987654321', 'Cambios de María')
            with open(EVIDENCE / 'sql-despues-actualizar.txt', 'w') as output:
                run(['psql', '-d', 'navi_academico', '-c', 'SELECT * FROM cliente ORDER BY id;'], env=pg_env, stdout=output)
            _, _, body = c.request('DELETE', f'/api/clientes/{ca["id"]}', expected=204, name='07 · Eliminar Carlos')
            check(body == b'', '204 sin cuerpo')
            c.request('GET', f'/api/clientes/{ca["id"]}', expected=404, name='07b · Carlos ya no existe')
            stop(academic)
            academic = app(academic_env, academic_port, EVIDENCE / 'academico.log', academic=True)
            processes.append(academic)
            persisted, _, _ = c.request('GET', '/api/clientes', name='08 · Persistencia después de reinicio real')
            check(persisted == [updated], 'María y sus cambios sobreviven al reinicio')
            c.request('POST', '/api/clientes', maria, 409, '09 · Correo duplicado')
            c.request('POST', '/api/clientes', {'apellido': 'Pérez', 'correo': 'x@y.co'}, 400, '10 · Sin nombre')
            c.request('POST', '/api/clientes', {**maria, 'correo': 'sinarroba'}, 400, '11 · Correo inválido')
            c.request('POST', '/api/clientes', b'{"nombre":', 400, '12 · JSON roto')
            c.request('POST', '/api/clientes', b'texto', 415, '13 · Texto plano', content_type='text/plain')
            c.request('POST', f'/api/clientes/{m["id"]}', maria, 405, '14 · POST con id')
            c.request('GET', '/api/clientes/abc', expected=400, name='15 · Id no numérico')
            missing = '/api/clientes/9223372036854775807'
            c.request('GET', missing, expected=404, name='16 · GET inexistente')
            c.request('PUT', missing, maria, 404, '17 · PUT inexistente')
            other, _, _ = c.request('POST', '/api/clientes', carlos, 201, 'Preparación caso 18')
            c.request('PUT', f'/api/clientes/{m["id"]}', {**changes, 'correo': other['correo']}, 409, '18 · Correo de otro cliente')
            c.request('PUT', '/api/clientes', changes, 400, '19 · PUT sin id')
            c.request('DELETE', missing, expected=404, name='20 · DELETE inexistente')
            c.request('DELETE', '/api/clientes', expected=400, name='21 · DELETE sin id')
            c.request('PUT', f'/api/clientes/{m["id"]}', b'no-json', 415, 'PUT exige JSON', content_type='text/plain')
            c.request('POST', '/api/clientes', maria, 415, 'Tipo JSON con sufijo inválido', content_type='application/json-invalid')
            c.request('POST', '/api/clientes', b'null', 400, 'JSON nulo')
            c.request('POST', '/api/clientes', b'{} {}', 400, 'JSON con contenido sobrante')
            c.request('POST', '/api/clientes', {**maria, 'nombre': 'x'*81}, 400, 'Nombre demasiado largo')
            c.request('POST', '/api/clientes', {**maria, 'telefono': '1'*21}, 400, 'Teléfono demasiado largo')
            c.request('GET', '/api/clientes/99999999999999999999999', expected=400, name='Id fuera de rango')
            c.request('GET', '/api/clientes/1/2', expected=400, name='Ruta de id inválida')
            stripped, _, _ = c.request('POST', '/api/clientes', {'id': 99999, 'nombre': '  Sol ', 'apellido': ' Red ', 'correo': ' SOL@TEST.LOCAL ', 'telefono': None}, 201, 'Normalización e id generado por PostgreSQL')
            check(stripped['id'] != 99999 and stripped['nombre'] == 'Sol' and stripped['telefono'] == '', 'Normalización y autoridad del id')

            normal_env = database(pg_env, 'navi_normal')
            normal_port = free_port()
            normal = app(normal_env, normal_port, EVIDENCE / 'normal.log')
            processes.append(normal)
            comprobar_verificacion_registro(normal_port)
            a, b = Client(normal_port), Client(normal_port)
            for route in ('/api/clientes', '/api/publicaciones', '/api/chat', '/api/auth/preferencias'):
                a.request('GET', route, expected=401, name='Sin sesión: ' + route)
            a.request('POST', '/api/auth/login', {'correo': 'a@test.local', 'password': 'x'}, 403, 'Login protegido de CSRF', csrf=False)
            session, sh = a.session()
            check('HttpOnly' in sh['Set-Cookie'] and 'SameSite=Strict' in sh['Set-Cookie'], 'Cookie segura para HTTP local')
            ua = a.register('alice')
            ub = b.register('bob')
            a.request('POST', '/api/clientes', maria, 403, 'Escritura sin CSRF rechazada', csrf=False)
            p, _, _ = a.request('POST', '/api/publicaciones', {'contenido': 'Señal de Alice', 'usuarioId': ub['id']}, 201, 'Crear publicación; ignorar autor enviado')
            check(p['usuarioId'] == ua['id'] and p['alias'] == 'alice', 'Autor se determina por sesión')
            b.request('PUT', f'/api/publicaciones/{p["id"]}', {'contenido': 'intrusión'}, 403, 'No editar publicaciones ajenas')
            b.request('DELETE', f'/api/publicaciones/{p["id"]}', expected=403, name='No borrar publicaciones ajenas')
            a.request('PUT', f'/api/publicaciones/{p["id"]}', {'contenido': 'Señal editada'}, name='Editar publicación propia')
            a.request('POST', '/api/publicaciones', {'contenido': ' '}, 400, 'Publicación vacía rechazada')
            messages, _, _ = a.request('POST', '/api/chat', {'contenido': 'Hola, me llamo Alicia', 'usuarioId': ub['id']}, 201, 'Chat ligero persistente')
            check(len(messages) == 2 and messages[-1]['proveedor'] == 'reglas', 'Bot claramente etiquetado')
            own, _, _ = a.request('GET', '/api/chat', name='Historial propio')
            foreign, _, _ = b.request('GET', f'/api/chat?usuario_id={ua["id"]}', name='Aislamiento del historial')
            check(len(own['mensajes']) == 2 and foreign['mensajes'] == [], 'El historial no confía en ids del navegador')
            a.request('GET', '/api/chat/2', expected=404, name='Sin ruta para historial ajeno')
            a.request('PUT', '/api/auth/perfil', {'descripcion': '<script>texto, no código</script>'}, name='Guardar descripción como texto')
            a.request('PUT', '/api/auth/preferencias', {'crt': 10, 'sonido': False, 'acento': 'ambar'}, name='Preferencias persistentes')
            a.request('PUT', '/api/auth/preferencias', {'crt': 31, 'acento': 'ambar'}, 400, 'Límite de CRT')
            # PNG real generado como fixture (sin librerías externas ni imágenes de usuarios).
            def chunk(kind, value):
                return struct.pack('>I', len(value)) + kind + value + struct.pack('>I', zlib.crc32(kind + value))
            png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 32, 32, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress((b'\x00' + b'\x14\x8a\xd0' * 32) * 32)) + chunk(b'IEND', b'')
            media, _, _ = a.request('PUT', '/api/perfil/imagenes/avatar', png, name='Subir avatar PNG real', content_type='image/png')
            avatar_url = media['avatarUrl']
            check(avatar_url and media['bannerUrl'] is None, 'Avatar pertenece a Alice')
            a.request('PUT', '/api/perfil/imagenes/banner', png, name='Subir banner real', content_type='image/png')
            image, ih, raw_image = a.request('GET', avatar_url, name='Leer avatar como imagen')
            check(ih['Content-Type'] == 'image/jpeg' and raw_image.startswith(b'\xff\xd8'), 'Imagen recodificada como JPEG')
            a.request('PUT', '/api/perfil/imagenes/avatar', b'<svg/>', 415, 'Rechazar SVG', content_type='image/svg+xml')
            a.request('PUT', '/api/perfil/imagenes/avatar', b'no-es-png', 400, 'Rechazar imagen falsa', content_type='image/png')
            a.request('PUT', '/api/perfil/imagenes/avatar', b'x' * (2*1024*1024+1), 413, 'Rechazar avatar mayor a 2 MiB', content_type='image/png')
            b.request('PUT', '/api/perfil/imagenes/avatar', png, 403, 'Imagen protegida por CSRF', content_type='image/png', csrf=False)
            b.request('PUT', f'/api/perfiles/{ua["id"]}/avatar', png, 404, 'No modificar foto ajena por id', content_type='image/png')
            bob_session, _ = b.session()
            check(bob_session['usuario']['avatarUrl'] is None, 'Bob no hereda imágenes de Alice')
            b.request('POST', '/api/chat', {'contenido': 'Me llamo Bruno.'}, 201, 'Memoria de otra cuenta')
            check(own['memoria'] == {'nombre': 'Alicia'} and foreign['memoria'] == {}, 'Memoria aislada y explícita')
            a.request('POST', '/api/auth/logout', expected=204, name='Cerrar sesión')
            a.request('GET', '/api/clientes', expected=401, name='Sesión invalidada')
            a.request('GET', avatar_url, expected=401, name='Imagen requiere sesión')
            a.session()
            a.request('POST', '/api/auth/login', {'correo': 'alice@test.local', 'password': 'incorrecta'}, 401, 'Contraseña incorrecta')
            stop(normal)
            normal = app(normal_env, normal_port, EVIDENCE / 'normal.log', provider='ollama')
            processes.append(normal)
            a = Client(normal_port)
            a.session()
            before = a.cookie()
            login, _, _ = a.request('POST', '/api/auth/login', {'correo': 'alice@test.local', 'password': 'Clave-segura-2026'}, name='Login tras reinicio')
            a.csrf = login['csrf']
            check(a.cookie() != before, 'Login renueva id de sesión')
            check(login['usuario']['preferencias']['crt'] == 10 and '<script>' in login['usuario']['descripcion'], 'Perfil y preferencias sobreviven al reinicio')
            hist, _, _ = a.request('GET', '/api/chat', name='Chat sobrevive al reinicio')
            check(len(hist['mensajes']) == 2 and hist['memoria'] == {'nombre': 'Alicia'}, 'Chat y memoria persistentes')
            check(login['usuario']['avatarUrl'] == avatar_url and login['usuario']['bannerUrl'], 'Foto y banner sobreviven al reinicio')
            a.request('GET', avatar_url, name='Imagen legible después del reinicio')
            feed, _, _ = a.request('GET', '/api/publicaciones', name='Muro sobrevive al reinicio')
            check(feed[0]['contenido'] == 'Señal editada', 'Muro persistente')
            fallback, _, _ = a.request('POST', '/api/chat', {'contenido': 'hola'}, 201, 'Caída real de Ollama y alternativa visible')
            check(fallback[-1]['proveedor'] == 'reglas' and 'Ollama no está disponible' in fallback[-1]['aviso'], 'Aviso visible de alternativa')
            a.request('POST', '/api/chat', {'contenido': '¿Cómo me llamo?'}, 201, 'Recuperar nombre en alternativa')
            a.request('DELETE', '/api/chat', expected=403, name='Borrar memoria exige CSRF', csrf=False)
            a.request('DELETE', '/api/chat', expected=204, name='Borrar conversación y memoria propias')
            cleared, _, _ = a.request('GET', '/api/chat', name='Confirmar borrado del chat')
            check(cleared['mensajes'] == [] and cleared['memoria'] == {}, 'Borrado completo')
            other = Client(normal_port); other.session()
            bob_login, _, _ = other.request('POST', '/api/auth/login', {'correo': 'bob@test.local', 'password': 'Clave-segura-2026'})
            other.csrf = bob_login['csrf']
            retained, _, _ = other.request('GET', '/api/chat', name='Borrado no afecta conversación ajena')
            check(retained['memoria'] == {'nombre': 'Bruno'} and len(retained['mensajes']) == 2, 'Bob conserva su memoria')
            removed, _, _ = a.request('DELETE', '/api/perfil/imagenes/avatar', name='Quitar foto propia')
            check(removed['avatarUrl'] is None and removed['bannerUrl'], 'Solo se elimina el avatar')
            a.request('GET', avatar_url, expected=404, name='Imagen eliminada no se sirve')
            a.request('DELETE', f'/api/publicaciones/{p["id"]}', expected=204, name='Eliminar publicación propia')
            hashes = subprocess.check_output(['psql', '-d', 'navi_normal', '-Atc', "SELECT count(*) FROM usuario WHERE password_hash = 'Clave-segura-2026'"], env=pg_env, text=True).strip()
            check(hashes == '0', 'No hay contraseñas planas en PostgreSQL')
            run(['pg_ctl', '-D', str(folder / 'pg/data'), '-m', 'fast', '-w', 'stop'], stdout=subprocess.DEVNULL)
            failure, _, _ = c.request('GET', '/api/clientes', expected=500, name='Base caída: error 500 genérico')
            check(failure == {'mensaje': 'Error interno del servidor'}, 'No exponer error SQL')
            postgres(folder / 'pg')
            c.request('GET', '/api/clientes', name='Recuperación de PostgreSQL')
            (EVIDENCE / 'http-results.json').write_text(json.dumps({'resultado': 'APROBADO', 'comprobacionesHTTP': len(results), 'pruebas': results}, indent=2, ensure_ascii=False))
            print(f'\nAPROBADO: {len(results)} comprobaciones HTTP, reinicios y pruebas Maven. Evidencia en docs/evidencias/.', flush=True)
        finally:
            for process in processes:
                stop(process)
            subprocess.run(['pg_ctl', '-D', str(folder / 'pg/data'), '-m', 'fast', '-w', 'stop'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


if __name__ == '__main__':
    main()
