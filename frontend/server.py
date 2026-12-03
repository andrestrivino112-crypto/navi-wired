#!/usr/bin/env python3
"""Servidor local de React compilado en dist/ y proxy /api al backend independiente."""
import argparse
import functools
import http.client
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import sys
from urllib.parse import unquote, urlsplit
from build import build_if_needed

ROOT = Path(__file__).resolve().parent
WEB_ROOT = ROOT / 'dist'
HOP_HEADERS = {'connection', 'keep-alive', 'proxy-authenticate', 'proxy-authorization',
               'te', 'trailer', 'transfer-encoding', 'upgrade'}
MAX_BODY = 8 * 1024 * 1024
CSP = ("default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
       "img-src 'self' blob:; connect-src 'self'; media-src 'self' blob:; "
       "object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'")


class FrontendHandler(SimpleHTTPRequestHandler):
    def __init__(self, *args, backend, public_origin=None, **kwargs):
        self.backend = backend
        self.public_origin = public_origin
        super().__init__(*args, directory=str(WEB_ROOT), **kwargs)

    def end_headers(self):
        self.send_header('X-Navi-Frontend', 'independent')
        self.send_header('X-Navi-UI', 'react')
        if not urlsplit(self.path).path.startswith('/api'):
            self.send_header('Cache-Control', 'no-cache')
        self.send_header('X-Content-Type-Options', 'nosniff')
        self.send_header('X-Frame-Options', 'DENY')
        self.send_header('Referrer-Policy', 'same-origin')
        self.send_header('Content-Security-Policy', CSP)
        super().end_headers()

    def fail(self, status, message):
        body = json.dumps({'mensaje': message}, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header('Content-Type', 'application/json; charset=utf-8')
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        if self.command != 'HEAD':
            self.wfile.write(body)

    def valid_host(self):
        try:
            if len(self.headers.get_all('Host', [])) != 1:
                return False
            host = urlsplit('http://' + self.headers.get('Host', ''))
            return (host.hostname in {'localhost', '127.0.0.1', '::1'}
                    and (host.port or 80) == self.server.server_port
                    and not host.username and not host.password
                    and not host.path and not host.query and not host.fragment)
        except ValueError:
            return False

    def dispatch(self):
        self.close_connection = True
        if not self.valid_host():
            self.fail(421, 'Utiliza localhost o 127.0.0.1 con el puerto del frontend')
            return
        if self.public_origin:
            origins = self.headers.get_all('Origin', [])
            if len(origins) > 1 or (origins and origins[0] != self.public_origin):
                self.fail(403, 'La petición no procede del enlace público de NAVI')
                return
        path = urlsplit(self.path)
        if path.scheme or path.netloc or not self.path.startswith('/'):
            self.fail(400, 'Ruta inválida')
        elif path.path == '/api' or path.path.startswith('/api/'):
            self.proxy()
        elif self.command not in {'GET', 'HEAD'}:
            self.fail(405, 'Los archivos del frontend solo admiten GET y HEAD')
        else:
            if self.command == 'HEAD':
                super().do_HEAD()
            else:
                super().do_GET()

    def send_head(self):
        requested = unquote(urlsplit(self.path).path)
        target = (WEB_ROOT / requested.lstrip('/')).resolve()
        allowed = requested in {'/', '/index.html'} or requested.startswith('/assets/')
        if not allowed or not target.is_relative_to(WEB_ROOT) or (target != WEB_ROOT and not target.is_file()):
            self.fail(404, 'Archivo del frontend no encontrado')
            return None
        # Vite compila la interfaz por separado; Java no incluye estos recursos.
        return super().send_head()

    def list_directory(self, path):
        self.fail(404, 'Directorio no disponible')
        return None

    def proxy(self):
        # Los navegadores envían Content-Length con JSON y Blob. Rechazar
        # cuerpos ambiguos evita interpretar dos peticiones de forma distinta.
        sizes = self.headers.get_all('Content-Length', [])
        if self.headers.get('Transfer-Encoding') or len(sizes) > 1:
            self.fail(400, 'El cuerpo necesita un único Content-Length')
            return
        try:
            size = int(sizes[0]) if sizes else 0
            if size < 0:
                raise ValueError()
        except ValueError:
            self.fail(400, 'Content-Length inválido')
            return
        if size > MAX_BODY:
            self.fail(413, 'El archivo supera el límite de 8 MiB')
            return
        self.connection.settimeout(30)
        try:
            body = self.rfile.read(size) if size else None
            if body is not None and len(body) != size:
                self.fail(400, 'El cuerpo está incompleto')
                return
        except TimeoutError:
            self.fail(408, 'Se agotó el tiempo para recibir el archivo')
            return
        blocked = HOP_HEADERS | {'content-length'}
        if self.public_origin:
            blocked.add('origin')
        blocked |= {h.strip().lower() for h in self.headers.get('Connection', '').split(',')}
        headers = {k: v for k, v in self.headers.items()
                   if k.lower() not in blocked and k.lower() != 'forwarded'
                   and not k.lower().startswith('x-forwarded-')}
        # El acceso local conserva Host/Origin. En el acceso por túnel se
        # valida primero el origen HTTPS exacto y se traduce solo el salto
        # interno HTTP; Spring mantiene su comprobación de origen y CSRF.
        if self.public_origin and self.headers.get('Origin'):
            headers['Origin'] = 'http://' + self.headers['Host']
        connection = http.client.HTTPConnection(self.backend.hostname, self.backend.port or 80, timeout=140)
        started = False
        try:
            connection.request(self.command, self.path, body=body, headers=headers)
            response = connection.getresponse()
            self.send_response(response.status)
            started = True
            blocked_response = HOP_HEADERS | {'content-security-policy', 'x-content-type-options',
                                               'x-frame-options', 'referrer-policy'}
            blocked_response |= {h.strip().lower() for h in response.getheader('Connection', '').split(',')}
            for key, value in response.getheaders():
                if key.lower() not in blocked_response:
                    if key.lower() == 'set-cookie' and self.public_origin:
                        if not any(part.strip().lower() == 'secure' for part in value.split(';')[1:]):
                            value += '; Secure'
                    self.send_header(key, value)
            self.end_headers()
            if self.command != 'HEAD':
                while chunk := response.read(65536):
                    self.wfile.write(chunk)
        except (OSError, http.client.HTTPException):
            if not started:
                self.fail(502, 'No se pudo conectar con el backend de NAVI. Comprueba que esté encendido')
        finally:
            connection.close()

    do_GET = dispatch
    do_HEAD = dispatch
    do_POST = dispatch
    do_PUT = dispatch
    do_DELETE = dispatch
    do_OPTIONS = dispatch
    do_PATCH = dispatch

    def log_message(self, format, *args):
        # No escribir rutas con búsquedas, cuerpos, cookies ni credenciales.
        if args and str(args[1] if len(args) > 1 else '').startswith(('4', '5')):
            sys.stderr.write(f'Frontend: HTTP {args[1]}\n')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--port', type=int, default=8086)
    parser.add_argument('--backend', default='http://127.0.0.1:8087')
    parser.add_argument('--public-origin', help='Origen HTTPS exacto del túnel; requiere Host interno local')
    args = parser.parse_args()
    backend = urlsplit(args.backend)
    if (backend.scheme != 'http' or backend.hostname not in {'127.0.0.1', 'localhost', '::1'}
            or backend.path not in {'', '/'} or backend.query or backend.fragment
            or backend.username or backend.password):
        parser.error('--backend debe ser un origen HTTP local, sin ruta ni credenciales')
    if not 1 <= args.port <= 65535 or not 1 <= (backend.port or 80) <= 65535:
        parser.error('Puerto fuera de rango')
    if backend.port == args.port:
        parser.error('Frontend y backend necesitan puertos distintos')
    public_origin = None
    if args.public_origin:
        origin = urlsplit(args.public_origin)
        try:
            valid = (origin.scheme == 'https' and origin.hostname
                     and not origin.username and not origin.password
                     and origin.path in {'', '/'} and not origin.query and not origin.fragment
                     and (origin.port is None or 1 <= origin.port <= 65535))
        except ValueError:
            valid = False
        if not valid:
            parser.error('--public-origin debe ser un origen HTTPS, sin ruta ni credenciales')
        public_origin = 'https://' + origin.netloc
    build_if_needed()
    handler = functools.partial(FrontendHandler, backend=backend, public_origin=public_origin)
    with ThreadingHTTPServer(('127.0.0.1', args.port), handler) as server:
        server.daemon_threads = True
        print(f'Frontend: http://127.0.0.1:{args.port} → API {args.backend}', flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == '__main__':
    main()
