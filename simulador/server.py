#!/usr/bin/env python3
"""Servidor del sistema externo simulado («Facturación remota»).

Es una aplicación aparte de NAVI WIRED: su propio puerto, sus propios archivos y
sin la sesión de NAVI. Lo único que reenvía hacia NAVI es el contrato SOAP
(`/api/soap/*`): el WSDL (GET) y las llamadas (POST). Cualquier otra ruta de la
API de NAVI no existe para este sistema.
"""
import argparse
import functools
import http.client
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import sys
from urllib.parse import unquote, urlsplit

PUBLICO = Path(__file__).resolve().parent / 'public'
SALTO_A_SALTO = {'connection', 'keep-alive', 'proxy-authenticate', 'proxy-authorization',
                 'te', 'trailer', 'transfer-encoding', 'upgrade'}
# Igual que el límite de NAVI para una llamada SOAP (TamanoFiltro.MAX_CUERPO).
MAX_CUERPO = 2 * 1024 * 1024
CSP = ("default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self'; "
       "connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'")


class SimuladorHandler(SimpleHTTPRequestHandler):
    def __init__(self, *args, backend, **kwargs):
        self.backend = backend
        super().__init__(*args, directory=str(PUBLICO), **kwargs)

    def end_headers(self):
        self.send_header('X-Sistema-Externo', 'simulado')
        self.send_header('Cache-Control', 'no-cache')
        self.send_header('X-Content-Type-Options', 'nosniff')
        self.send_header('X-Frame-Options', 'DENY')
        self.send_header('Referrer-Policy', 'same-origin')
        self.send_header('Content-Security-Policy', CSP)
        super().end_headers()

    def fallar(self, estado, mensaje):
        cuerpo = json.dumps({'mensaje': mensaje}, ensure_ascii=False).encode()
        self.send_response(estado)
        self.send_header('Content-Type', 'application/json; charset=utf-8')
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Content-Length', str(len(cuerpo)))
        self.end_headers()
        if self.command != 'HEAD':
            self.wfile.write(cuerpo)

    def host_valido(self):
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

    def despachar(self):
        self.close_connection = True
        if not self.host_valido():
            self.fallar(421, 'Usa localhost o 127.0.0.1 con el puerto del sistema externo')
            return
        ruta = urlsplit(self.path)
        if ruta.scheme or ruta.netloc or not self.path.startswith('/'):
            self.fallar(400, 'Ruta inválida')
        elif ruta.path.startswith('/api/soap/'):
            if self.command in {'GET', 'POST'}:
                self.reenviar()
            else:
                self.fallar(405, 'El servicio SOAP solo admite GET (WSDL) y POST (llamadas)')
        elif ruta.path == '/api' or ruta.path.startswith('/api/'):
            self.fallar(404, 'Este sistema solo conoce el servicio SOAP de NAVI')
        elif self.command not in {'GET', 'HEAD'}:
            self.fallar(405, 'Los archivos del simulador solo admiten GET y HEAD')
        elif self.command == 'HEAD':
            super().do_HEAD()
        else:
            super().do_GET()

    def send_head(self):
        pedido = unquote(urlsplit(self.path).path)
        destino = (PUBLICO / pedido.lstrip('/')).resolve()
        if not destino.is_relative_to(PUBLICO) or (destino != PUBLICO and not destino.is_file()):
            self.fallar(404, 'Archivo del simulador no encontrado')
            return None
        return super().send_head()

    def list_directory(self, path):
        self.fallar(404, 'Directorio no disponible')
        return None

    def reenviar(self):
        tamanos = self.headers.get_all('Content-Length', [])
        if self.headers.get('Transfer-Encoding') or len(tamanos) > 1:
            self.fallar(400, 'El cuerpo necesita un único Content-Length')
            return
        try:
            tamano = int(tamanos[0]) if tamanos else 0
            if tamano < 0:
                raise ValueError()
        except ValueError:
            self.fallar(400, 'Content-Length inválido')
            return
        if tamano > MAX_CUERPO:
            self.fallar(413, 'La llamada SOAP supera el límite de 2 MiB')
            return
        self.connection.settimeout(30)
        try:
            cuerpo = self.rfile.read(tamano) if tamano else None
            if cuerpo is not None and len(cuerpo) != tamano:
                self.fallar(400, 'El cuerpo está incompleto')
                return
        except TimeoutError:
            self.fallar(408, 'Se agotó el tiempo para recibir la llamada')
            return
        # Este sistema no es un usuario de NAVI: no reenvía cookies; se identifica con X-Api-Key.
        bloqueadas = SALTO_A_SALTO | {'content-length', 'cookie', 'forwarded'}
        bloqueadas |= {h.strip().lower() for h in self.headers.get('Connection', '').split(',')}
        cabeceras = {k: v for k, v in self.headers.items()
                     if k.lower() not in bloqueadas and not k.lower().startswith('x-forwarded-')}
        conexion = http.client.HTTPConnection(self.backend.hostname, self.backend.port or 80, timeout=140)
        empezo = False
        try:
            conexion.request(self.command, self.path, body=cuerpo, headers=cabeceras)
            respuesta = conexion.getresponse()
            self.send_response(respuesta.status)
            empezo = True
            descartar = SALTO_A_SALTO | {'content-security-policy', 'x-content-type-options', 'x-frame-options',
                                         'referrer-policy', 'set-cookie'}
            descartar |= {h.strip().lower() for h in respuesta.getheader('Connection', '').split(',')}
            for clave, valor in respuesta.getheaders():
                if clave.lower() not in descartar:
                    self.send_header(clave, valor)
            self.end_headers()
            while trozo := respuesta.read(65536):
                self.wfile.write(trozo)
        except (OSError, http.client.HTTPException):
            if not empezo:
                self.fallar(502, 'No se pudo conectar con NAVI. Comprueba que el backend esté encendido')
        finally:
            conexion.close()

    do_GET = despachar
    do_HEAD = despachar
    do_POST = despachar
    do_PUT = despachar
    do_DELETE = despachar
    do_OPTIONS = despachar
    do_PATCH = despachar

    def log_message(self, format, *args):
        # No registrar rutas con búsquedas ni cuerpos: solo los errores HTTP.
        if len(args) > 1 and str(args[1]).startswith(('4', '5')):
            sys.stderr.write(f'Simulador: HTTP {args[1]}\n')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--port', type=int, default=8088, help='Puerto de este sistema externo')
    parser.add_argument('--backend', default='http://127.0.0.1:8087', help='Origen del backend de NAVI')
    args = parser.parse_args()
    backend = urlsplit(args.backend)
    if (backend.scheme != 'http' or backend.hostname not in {'127.0.0.1', 'localhost', '::1'}
            or backend.path not in {'', '/'} or backend.query or backend.fragment
            or backend.username or backend.password):
        parser.error('--backend debe ser un origen HTTP local, sin ruta ni credenciales')
    if not 1 <= args.port <= 65535 or not 1 <= (backend.port or 80) <= 65535:
        parser.error('Puerto fuera de rango')
    if backend.port == args.port:
        parser.error('El simulador y NAVI necesitan puertos distintos')
    handler = functools.partial(SimuladorHandler, backend=backend)
    with ThreadingHTTPServer(('127.0.0.1', args.port), handler) as servidor:
        servidor.daemon_threads = True
        print(f'Sistema externo simulado: http://127.0.0.1:{args.port} → SOAP de NAVI en {args.backend}/api/soap/externo', flush=True)
        try:
            servidor.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == '__main__':
    main()
