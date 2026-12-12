#!/usr/bin/env python3
"""Carga real de 200 000 registros por SOAP: JAR con heap de 384 MB, PostgreSQL desechable y el proxy del frontend."""
import http.client
import json
import re
import subprocess
import tempfile
import threading
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from shutil import copy2
from support import ROOT, postgres, database, app, frontend, stop, run, free_port

NS = 'urn:naviwired:externo'
ENV_NS = 'http://schemas.xmlsoap.org/soap/envelope/'
CLAVE = 'clave-de-verificacion-soap-masiva'
TOTAL, LOTE = 200_000, 2000
EVIDENCIA = ROOT / 'docs/evidencias'
resultados = {}
candado = threading.Lock()


def check(condicion, descripcion):
    if not condicion:
        raise AssertionError(descripcion)
    print('  OK', descripcion, flush=True)


# ---------- Cliente SOAP mínimo ----------
NOMBRES = ['Ana', 'Luis', 'María', 'José', 'Carla', 'Pedro', 'Lucía', 'Mateo', 'Elena', 'Diego']
APELLIDOS = ['Paz', 'Mora', 'Vega', 'Ríos', 'Soto', 'León', 'Cruz', 'Nieto', 'Lara', 'Pino']


def registro(n, prefijo='EXT'):
    seis = f'{n:06d}'
    buzon = 'usuario' if prefijo == 'EXT' else prefijo.lower()  # cliente.correo es único en todo NAVI
    return (f'<registro><codigoExterno>{prefijo}-{seis}</codigoExterno><nombre>{NOMBRES[n % 10]}</nombre>'
            f'<apellido>{APELLIDOS[(n // 10) % 10]}</apellido><correo>{buzon}{seis}@externo.test</correo>'
            f'<telefono>09{n % 10**8:08d}</telefono></registro>')


def sobre(cuerpo):
    return f'<?xml version="1.0" encoding="UTF-8"?><s:Envelope xmlns:s="{ENV_NS}"><s:Body>{cuerpo}</s:Body></s:Envelope>'


def registrar(sistema, desde, hasta, prefijo='EXT'):
    filas = ''.join(registro(n, prefijo) for n in range(desde, hasta + 1))
    return sobre(f'<Registrar xmlns="{NS}"><sistema>{sistema}</sistema>{filas}</Registrar>')


def consultar(sistema, codigo=None):
    criterio = f'<codigoExterno>{codigo}</codigoExterno>' if codigo else ''
    return sobre(f'<Consultar xmlns="{NS}"><sistema>{sistema}</sistema>{criterio}</Consultar>')


def llamar(puerto, cuerpo, operacion='Registrar', clave=CLAVE, timeout=90, ruta='/api/soap/externo'):
    cabeceras = {'Content-Type': 'text/xml; charset=utf-8', 'SOAPAction': f'"{NS}:{operacion}"'}
    if clave is not None:
        cabeceras['X-Api-Key'] = clave
    conexion = http.client.HTTPConnection('127.0.0.1', puerto, timeout=timeout)
    try:
        conexion.request('POST', ruta, body=cuerpo.encode(), headers=cabeceras)
        respuesta = conexion.getresponse()
        return respuesta.status, {k.lower(): v for k, v in respuesta.getheaders()}, respuesta.read().decode()
    finally:
        conexion.close()


def get(puerto, ruta, timeout=10):
    inicio = time.perf_counter()
    try:
        with urllib.request.urlopen(f'http://127.0.0.1:{puerto}{ruta}', timeout=timeout) as respuesta:
            return respuesta.status, respuesta.read().decode(), respuesta.headers, time.perf_counter() - inicio
    except urllib.error.HTTPError as error:
        return error.code, error.read().decode(), error.headers, time.perf_counter() - inicio


def contar_lote(texto):
    nodo = ET.fromstring(texto).find(f'.//{{{NS}}}RegistrarResponse')
    return {k: int(nodo.findtext(f'{{{NS}}}{k}')) for k in ('recibidos', 'insertados', 'duplicados', 'rechazados')}


def total(texto):
    return int(ET.fromstring(texto).find(f'.//{{{NS}}}ConsultarResponse').findtext(f'{{{NS}}}total'))


def fault(texto):
    nodo = ET.fromstring(texto).find(f'.//{{{ENV_NS}}}Fault')
    return (nodo.findtext('faultcode') or '').split(':')[-1], nodo.findtext('faultstring') or '', ET.tostring(nodo, encoding='unicode')


def clientes_de(sistema):
    return f"SELECT count(*) FROM cliente c JOIN origen o ON o.id=c.origen_id WHERE o.codigo='{sistema}'"


def memoria(pid):
    valores = {}
    for linea in Path(f'/proc/{pid}/status').read_text().splitlines():
        if linea.startswith(('VmRSS', 'VmHWM')):
            valores[linea.split(':')[0]] = int(linea.split()[1]) // 1024
    return valores


class Monitor(threading.Thread):
    """Comprueba cada 200 ms que la API existente sigue respondiendo mientras NAVI recibe lotes."""
    def __init__(self, puerto):
        super().__init__(daemon=True)
        self.puerto, self.parar = puerto, threading.Event()
        self.latencias, self.fallos = [], []

    def run(self):
        while not self.parar.is_set():
            for ruta in ('/api/estado', '/api/clientes'):
                try:
                    estado, _, _, segundos = get(self.puerto, ruta)
                    self.latencias.append(segundos)
                    if estado != 200:
                        self.fallos.append((ruta, estado))
                except Exception as error:  # noqa: BLE001 - cualquier fallo cuenta como incumplimiento
                    self.fallos.append((ruta, repr(error)))
            self.parar.wait(0.2)


def enviar_lote(puerto, numero, estadisticas):
    """Envía el lote `numero` (1..100); espera y repite mientras NAVI responda OCUPADO."""
    desde = (numero - 1) * LOTE + 1
    cuerpo = registrar('SIM-FACT', desde, desde + LOTE - 1)
    while True:
        estado, cabeceras, texto = llamar(puerto, cuerpo)
        if estado == 503:
            check_503 = 'OCUPADO' in texto and cabeceras.get('retry-after') == '1'
            if not check_503:
                raise AssertionError('503 sin OCUPADO/Retry-After: ' + texto[:200])
            with candado:
                estadisticas['reintentos'] += 1
            time.sleep(1)
            continue
        if estado != 200:
            raise AssertionError(f'lote {numero}: HTTP {estado}: {texto[:300]}')
        return contar_lote(texto)


def cargar(puerto, nombre):
    estadisticas = {'reintentos': 0}
    suma = {'insertados': 0, 'duplicados': 0, 'rechazados': 0}
    inicio = time.perf_counter()
    with ThreadPoolExecutor(max_workers=2) as pool:
        for conteo in pool.map(lambda n: enviar_lote(puerto, n, estadisticas), range(1, TOTAL // LOTE + 1)):
            for clave in suma:
                suma[clave] += conteo[clave]
    segundos = time.perf_counter() - inicio
    print(f'  {nombre}: {segundos:.1f} s, {TOTAL / segundos:,.0f} registros/s, {estadisticas["reintentos"]} reintentos', flush=True)
    return suma, segundos, estadisticas['reintentos']


def main():
    EVIDENCIA.mkdir(parents=True, exist_ok=True)
    procesos = []
    with tempfile.TemporaryDirectory(prefix='navi-soap-') as temporal:
        carpeta = Path(temporal)
        pg = postgres(carpeta / 'pg')

        def psql(sentencia):
            return subprocess.check_output(['psql', '-d', 'navi_soap', '-Atc', sentencia], env=pg, text=True).strip()

        try:
            print('Compilando el JAR…', flush=True)
            run([str(ROOT / 'mvnw'), '--batch-mode', '-q', '-DskipTests', 'package'], stdout=subprocess.DEVNULL)
            copy2(ROOT / 'backend/target/navi-wired-1.0.0.jar', carpeta / 'app.jar')
            pg['NAVI_APP_JAR'] = str(carpeta / 'app.jar')
            entorno = {**database(pg, 'navi_soap'), 'NAVI_SOAP_KEY': CLAVE, 'JAVA_TOOL_OPTIONS': '-Xmx384m'}
            log = carpeta / 'app.log'
            puerto_api, puerto_web = free_port(), free_port()
            backend = app(entorno, puerto_api, log, academic=True)
            procesos.append(backend)
            web = frontend(puerto_api, puerto_web, carpeta / 'web.log')
            procesos.append(web)
            pid = backend.pid

            print('1. Contrato y seguridad', flush=True)
            estado, texto, _, _ = get(puerto_web, '/api/soap/externo.wsdl')
            wsdl = ET.fromstring(texto)
            operaciones = {o.get('name') for o in wsdl.iter('{http://schemas.xmlsoap.org/wsdl/}operation')}
            direccion = next(wsdl.iter('{http://schemas.xmlsoap.org/wsdl/soap/}address')).get('location')
            check(estado == 200 and {'Consultar', 'Registrar'} <= operaciones, 'el WSDL público ofrece Consultar y Registrar')
            check(direccion == f'http://127.0.0.1:{puerto_web}/api/soap/externo', 'el WSDL apunta al servicio activo')
            check(psql('SELECT count(*) FROM origen') == '5', 'el catálogo de orígenes cargó solo al arrancar (5 filas)')
            for clave, etiqueta in ((None, 'sin clave'), ('otra-clave', 'con clave incorrecta')):
                estado, _, texto = llamar(puerto_web, registrar('SIM-FACT', 1, 1), clave=clave)
                check(estado == 401 and fault(texto)[0] == 'Client', f'{etiqueta}: 401 con Fault Client')
            estado, _, texto = llamar(puerto_web, 'x' * (2 * 1024 * 1024 + 1))
            check(estado == 413 and fault(texto)[0] == 'Client', 'cuerpo de 2 MiB + 1: 413')
            conexion = http.client.HTTPConnection('127.0.0.1', puerto_api, timeout=20)
            conexion.request('POST', '/api/soap/externo', body=iter([b'<a/>', b'<b/>']),
                             headers={'X-Api-Key': CLAVE, 'Content-Type': 'text/xml'}, encode_chunked=True)
            respuesta = conexion.getresponse()
            check(respuesta.status == 413, 'cuerpo troceado sin Content-Length: 413')
            respuesta.read(); conexion.close()
            for etiqueta, cuerpo in (('lote vacío', sobre(f'<Registrar xmlns="{NS}"><sistema>SIM-FACT</sistema></Registrar>')),
                                     ('lote de 2001', registrar('SIM-FACT', 1, 2001)),
                                     ('sistema desconocido', registrar('NO-EXISTE', 1, 1))):
                estado, _, texto = llamar(puerto_web, cuerpo)
                codigo, mensaje, _ = fault(texto)
                check(estado >= 400 and codigo == 'Client' and mensaje, f'{etiqueta}: HTTP {estado}, SOAP Fault Client ({mensaje})')
            estado, _, texto = llamar(puerto_web, '<esto no es xml')
            check(estado >= 400, f'XML mal formado: error HTTP {estado} controlado')
            estado, _, texto = llamar(puerto_web, registrar('SIM-SUCURSAL', 1, 1, 'SMOKE'))
            check(estado == 200 and contar_lote(texto)['insertados'] == 1, 'tras los errores, un lote válido se acepta')
            estado, texto, cabeceras, _ = get(puerto_web, '/api/clientes')
            check(estado == 200 and len(json.loads(texto)) == 1 and cabeceras['X-Total-Clientes'] == '1', 'el registro SOAP aparece en GET /api/clientes')
            check(get(puerto_web, '/api/soap/cedula.wsdl')[0] == 200, 'el SOAP de cédula sigue publicado')

            print(f'2. Carga de {TOTAL:,} registros ({TOTAL // LOTE} lotes de {LOTE}, 2 en paralelo, heap 384 MB)', flush=True)
            antes = memoria(pid)
            monitor = Monitor(puerto_web)
            monitor.start()
            suma, segundos, reintentos = cargar(puerto_web, 'primera carga')
            monitor.parar.set(); monitor.join()
            despues = memoria(pid)
            check(backend.poll() is None and backend.pid == pid, 'el proceso Java sigue vivo, sin reiniciarse')
            check(suma == {'insertados': TOTAL, 'duplicados': 0, 'rechazados': 0}, f'insertados exactamente {TOTAL:,}')
            check(psql(clientes_de('SIM-FACT')) == str(TOTAL), 'PostgreSQL contiene exactamente 200 000 clientes de SIM-FACT')
            estado, _, texto = llamar(puerto_web, consultar('SIM-FACT'), 'Consultar')
            check(estado == 200 and total(texto) == TOTAL, 'Consultar devuelve total = 200000')
            estado, _, texto = llamar(puerto_web, consultar('SIM-FACT', 'EXT-123456'), 'Consultar')
            check('usuario123456@externo.test' in texto, 'Consultar por código devuelve el registro EXT-123456')
            estado, texto, cabeceras, _ = get(puerto_web, '/api/clientes')
            check(len(json.loads(texto)) == 1000 and cabeceras['X-Total-Clientes'] == str(TOTAL + 1),
                  'GET /api/clientes sin parámetros devuelve como máximo 1000 y el total real')
            maximo = max(monitor.latencias) if monitor.latencias else 0
            check(len(monitor.latencias) >= 20 and not monitor.fallos, f'la API existente respondió siempre durante la carga ({len(monitor.latencias)} sondeos)')
            check(maximo < 2.0, f'latencia máxima de la API existente {maximo * 1000:.0f} ms (< 2000 ms)')
            check(despues['VmHWM'] < 1024, f'pico de memoria del proceso {despues["VmHWM"]} MB (< 1024 MB)')
            resultados.update(registros=TOTAL, lote=LOTE, paralelo=2, heap_maximo_mb=384, segundos=round(segundos, 1),
                              registros_por_segundo=round(TOTAL / segundos), reintentos_por_ocupado=reintentos,
                              memoria_antes_mb=antes, memoria_despues_mb=despues, sondeos_api=len(monitor.latencias),
                              latencia_maxima_api_ms=round(maximo * 1000), fallos_api=len(monitor.fallos))

            print('3. Idempotencia: reenviar todo', flush=True)
            suma, segundos, _ = cargar(puerto_web, 'reenvío completo')
            check(suma == {'insertados': 0, 'duplicados': TOTAL, 'rechazados': 0}, 'el reenvío inserta 0 y cuenta 200 000 duplicados')
            check(psql(clientes_de('SIM-FACT')) == str(TOTAL), 'el conteo sigue en 200 000')
            resultados['segundos_reenvio'] = round(segundos, 1)

            print('4. Saturación controlada: 12 lotes de 2000 a la vez, directo al backend', flush=True)
            barrera = threading.Barrier(12)

            def simultaneo(i):
                cuerpo = registrar('SIM-SUCURSAL', 10_000 + i * LOTE, 10_000 + i * LOTE + LOTE - 1, 'SAT')
                barrera.wait()
                return i, cuerpo, llamar(puerto_api, cuerpo)

            with ThreadPoolExecutor(max_workers=12) as pool:
                respuestas = list(pool.map(simultaneo, range(12)))
            estados = [r[2][0] for r in respuestas]
            ocupados = [r for r in respuestas if r[2][0] == 503]
            check(set(estados) <= {200, 503}, f'ninguna respuesta fue un error inesperado: {sorted(set(estados))}')
            check(len(ocupados) >= 1 and estados.count(200) >= 2, f'{len(ocupados)} lotes recibieron 503 y {estados.count(200)} se procesaron')
            check(all(r[2][1].get('retry-after') == '1' and 'OCUPADO' in r[2][2] and fault(r[2][2])[0] == 'Server' for r in ocupados),
                  'cada 503 trae Retry-After: 1 y un Fault Server con detalle OCUPADO')
            check(get(puerto_api, '/api/estado')[0] == 200, '/api/estado responde justo después')
            for _, cuerpo, _ in ocupados:
                estado, _, texto = llamar(puerto_api, cuerpo)
                check(estado == 200 and contar_lote(texto)['insertados'] == LOTE, 'un lote que recibió 503 se acepta al reintentar')
            resultados['saturacion'] = {'simultaneos': 12, 'rechazados_503': len(ocupados), 'aceptados_200': estados.count(200)}
            check(psql(clientes_de('SIM-SUCURSAL')) == str(1 + 12 * LOTE),
                  'SIM-SUCURSAL tiene exactamente 1 + 12 × 2000 filas')

            print('5. Reinicio: persistencia, semilla y clave generada', flush=True)
            stop(backend); procesos.remove(backend)
            sin_clave = {k: v for k, v in entorno.items() if k != 'NAVI_SOAP_KEY'}
            backend = app(sin_clave, puerto_api, log, academic=True)
            procesos.append(backend)
            generadas = re.findall(r'Clave SOAP del sistema externo \(generada\): (\S+)', log.read_text())
            check(len(generadas) == 1, 'sin NAVI_SOAP_KEY el backend genera y registra una clave')
            estado, _, texto = llamar(puerto_api, consultar('SIM-FACT'), 'Consultar', clave=CLAVE)
            check(estado == 401, 'la clave anterior ya no sirve')
            estado, _, texto = llamar(puerto_api, consultar('SIM-FACT'), 'Consultar', clave=generadas[0])
            check(estado == 200 and total(texto) == TOTAL, 'tras reiniciar, la clave generada funciona y siguen los 200 000 registros')
            check(psql('SELECT count(*) FROM origen') == '5', 'el catálogo no se duplicó al arrancar de nuevo')

            resultados['correcto'] = True
            (EVIDENCIA / 'soap-masivo-results.json').write_text(json.dumps(resultados, indent=2, ensure_ascii=False) + '\n')
            print('\nTODO CORRECTO:', json.dumps(resultados, ensure_ascii=False), flush=True)
        finally:
            for proceso in reversed(procesos):
                stop(proceso)
            subprocess.run(['pg_ctl', '-D', str(carpeta / 'pg/data'), '-m', 'fast', '-w', 'stop'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


if __name__ == '__main__':
    main()
