"""Pruebas del servidor del simulador: aplicación aparte, con su propio puerto y sin sesión de NAVI.

Se ejecutan con:  python3 -m unittest discover -s simulador/test -p 'test_*.py'
Levantan un «NAVI falso» y el simulador en puertos libres; no necesitan PostgreSQL ni Java.
"""
import http.client
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import socket
import subprocess
import sys
import threading
import time
import unittest

RAIZ = Path(__file__).resolve().parents[2]
SERVIDOR = RAIZ / 'simulador' / 'server.py'
recibidas = []


class NaviFalso(BaseHTTPRequestHandler):
    def _responder(self):
        largo = int(self.headers.get('Content-Length') or 0)
        cuerpo = self.rfile.read(largo) if largo else b''
        recibidas.append({'metodo': self.command, 'ruta': self.path, 'cabeceras': dict(self.headers), 'cuerpo': cuerpo})
        datos = b'<respuesta/>'
        self.send_response(200)
        self.send_header('Content-Type', 'text/xml')
        self.send_header('Set-Cookie', 'NAVI=secreta; Path=/')
        self.send_header('Content-Length', str(len(datos)))
        self.end_headers()
        self.wfile.write(datos)

    do_GET = do_POST = do_PUT = do_DELETE = _responder

    def log_message(self, *_):
        pass


def puerto_libre():
    with socket.socket() as s:
        s.bind(('127.0.0.1', 0))
        return s.getsockname()[1]


def esperar(puerto):
    for _ in range(100):
        try:
            socket.create_connection(('127.0.0.1', puerto), timeout=0.2).close()
            return
        except OSError:
            time.sleep(0.05)
    raise RuntimeError('El simulador no arrancó')


def pedir(puerto, metodo, ruta, cuerpo=None, cabeceras=None):
    conexion = http.client.HTTPConnection('127.0.0.1', puerto, timeout=10)
    try:
        conexion.request(metodo, ruta, body=cuerpo, headers=cabeceras or {})
        respuesta = conexion.getresponse()
        return respuesta.status, {k.lower(): v for k, v in respuesta.getheaders()}, respuesta.read()
    finally:
        conexion.close()


class ServidorSimuladorTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.navi = ThreadingHTTPServer(('127.0.0.1', 0), NaviFalso)
        cls.navi.daemon_threads = True
        threading.Thread(target=cls.navi.serve_forever, daemon=True).start()
        cls.puerto = puerto_libre()
        cls.proceso = subprocess.Popen(
            [sys.executable, str(SERVIDOR), '--port', str(cls.puerto), '--backend', f'http://127.0.0.1:{cls.navi.server_port}'],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        esperar(cls.puerto)

    @classmethod
    def tearDownClass(cls):
        cls.proceso.terminate()
        cls.proceso.wait(timeout=5)
        cls.navi.shutdown()

    def setUp(self):
        recibidas.clear()

    def test_sirve_la_pagina_propia_del_sistema_externo(self):
        estado, cabeceras, cuerpo = pedir(self.puerto, 'GET', '/')
        self.assertEqual(estado, 200)
        self.assertIn(b'Facturaci', cuerpo)
        self.assertIn("default-src 'self'", cabeceras['content-security-policy'])
        self.assertEqual(pedir(self.puerto, 'GET', '/soap.js')[0], 200)
        self.assertEqual(pedir(self.puerto, 'GET', '/externo.css')[0], 200)

    def test_no_sirve_archivos_fuera_de_public(self):
        for ruta in ('/../server.py', '/%2e%2e/server.py', '/test/test_servidor.py', '/server.py'):
            self.assertEqual(pedir(self.puerto, 'GET', ruta)[0], 404, ruta)

    def test_reenvia_el_wsdl_y_las_llamadas_soap_a_navi(self):
        estado, _, cuerpo = pedir(self.puerto, 'GET', '/api/soap/externo.wsdl')
        self.assertEqual((estado, cuerpo), (200, b'<respuesta/>'))
        estado, _, _ = pedir(self.puerto, 'POST', '/api/soap/externo', b'<x/>',
                             {'Content-Type': 'text/xml', 'X-Api-Key': 'clave', 'SOAPAction': '"urn:naviwired:externo:Registrar"'})
        self.assertEqual(estado, 200)
        enviada = recibidas[-1]
        self.assertEqual((enviada['metodo'], enviada['ruta'], enviada['cuerpo']), ('POST', '/api/soap/externo', b'<x/>'))
        self.assertEqual(enviada['cabeceras']['X-Api-Key'], 'clave')

    def test_no_es_un_proxy_de_toda_la_api_de_navi(self):
        for ruta in ('/api/clientes', '/api/auth/sesion', '/api/soap', '/api/soapx/externo'):
            estado, _, _ = pedir(self.puerto, 'GET', ruta)
            self.assertEqual(estado, 404, ruta)
        self.assertEqual(recibidas, [])

    def test_no_comparte_la_sesion_de_navi(self):
        pedir(self.puerto, 'POST', '/api/soap/externo', b'<x/>', {'Cookie': 'NAVI=mi-sesion', 'Content-Type': 'text/xml'})
        self.assertNotIn('Cookie', recibidas[-1]['cabeceras'])
        _, cabeceras, _ = pedir(self.puerto, 'GET', '/api/soap/externo.wsdl')
        self.assertNotIn('set-cookie', cabeceras)

    def test_rechaza_otro_host_y_metodos_no_soap(self):
        self.assertEqual(pedir(self.puerto, 'GET', '/', cabeceras={'Host': 'ejemplo.com'})[0], 421)
        self.assertEqual(pedir(self.puerto, 'PUT', '/api/soap/externo', b'<x/>')[0], 405)
        self.assertEqual(pedir(self.puerto, 'POST', '/index.html', b'x')[0], 405)

    def test_limita_el_tamano_del_cuerpo(self):
        # Basta con declarar el tamaño: el simulador responde sin esperar el cuerpo.
        with socket.create_connection(('127.0.0.1', self.puerto), timeout=10) as s:
            s.sendall((f'POST /api/soap/externo HTTP/1.1\r\nHost: 127.0.0.1:{self.puerto}\r\n'
                       f'Content-Length: {2 * 1024 * 1024 + 1}\r\n\r\n').encode())
            respuesta = s.recv(4096).decode()
        self.assertTrue(respuesta.startswith('HTTP/1.0 413') or respuesta.startswith('HTTP/1.1 413'), respuesta)
        self.assertEqual(recibidas, [])

    def test_si_navi_esta_apagado_responde_502_legible(self):
        apagado, propio = puerto_libre(), puerto_libre()
        proceso = subprocess.Popen(
            [sys.executable, str(SERVIDOR), '--port', str(propio), '--backend', f'http://127.0.0.1:{apagado}'],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        try:
            esperar(propio)
            estado, _, cuerpo = pedir(propio, 'GET', '/api/soap/externo.wsdl')
            self.assertEqual(estado, 502)
            self.assertIn('NAVI', json.loads(cuerpo)['mensaje'])
        finally:
            proceso.terminate()
            proceso.wait(timeout=5)

    def test_exige_puertos_distintos_para_simulador_y_navi(self):
        resultado = subprocess.run([sys.executable, str(SERVIDOR), '--port', '8087', '--backend', 'http://127.0.0.1:8087'],
                                   capture_output=True, text=True, timeout=10)
        self.assertNotEqual(resultado.returncode, 0)


if __name__ == '__main__':
    unittest.main()
