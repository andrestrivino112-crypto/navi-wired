#!/usr/bin/env python3
"""Revisión visual con una base desechable. Nunca usa los datos de desarrollo."""
import argparse
import os
from pathlib import Path
import subprocess
import shutil
import tempfile
from support import ROOT, postgres, database, app, stop, run, free_port, frontend, frontend_dev, simulador

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--layout-only', action='store_true', help='Solo regresión de lectura y scroll')
parser.add_argument('--format-only', action='store_true', help='Solo formato React y copia segura de código')
parser.add_argument('--motion-only', action='store_true', help='Animaciones Y2K, preferencias y cierre de sesión visible')
parser.add_argument('--queries-only', action='store_true', help='Filtros y paginación SQL en Contactos, Muro y Personas')
parser.add_argument('--benchmark-only', action='store_true', help='Benchmark REST/Servlet real de usuarios, exportación y móvil')
parser.add_argument('--contactos-only', action='store_true', help='CRUD de Contactos: origen, SOAP en el front, Guardar deshabilitado y errores por campo')
parser.add_argument('--simulador-only', action='store_true', help='Sistema externo simulado en su propio puerto: WSDL, Registrar, Consultar, Fault y el registro visible en NAVI')
parser.add_argument('--dev', action='store_true', help='Comprobar con el servidor Vite de desarrollo')
args = parser.parse_args()

with tempfile.TemporaryDirectory(prefix='navi-visual-') as temporary:
    folder = Path(temporary)
    env = database(postgres(folder / 'pg'), 'navi_visual')
    shutil.copy2(ROOT / 'backend/target/navi-wired-1.0.0.jar', folder / 'app.jar')
    env['NAVI_APP_JAR'] = str(folder / 'app.jar')
    port = free_port()
    process = None
    web_process = None
    sim_process = None
    try:
        (ROOT / 'docs/evidencias/visual.log').write_text('')
        env['NAVI_SOAP_KEY'] = 'clave-visual-de-prueba'
        process = app(env, port, ROOT / 'docs/evidencias/visual.log')
        web_port = free_port()
        web_process = (frontend_dev if args.dev else frontend)(port, web_port, ROOT / 'docs/evidencias/frontend.log')
        env['NAVI_URL'] = f'http://127.0.0.1:{web_port}'
        if args.simulador_only:
            sim_port = free_port()
            sim_process = simulador(port, sim_port, ROOT / 'docs/evidencias/simulador.log')
            env['SIMULADOR_URL'] = f'http://127.0.0.1:{sim_port}'
        if args.layout_only:
            env['NAVI_LAYOUT_ONLY'] = '1'
        if args.format_only:
            env['NAVI_FORMAT_ONLY'] = '1'
        script = 'scripts/simulador-browser-check.cjs' if args.simulador_only else 'scripts/contactos-browser-check.cjs' if args.contactos_only else 'scripts/benchmark-browser-check.cjs' if args.benchmark_only else 'scripts/query-browser-check.cjs' if args.queries_only else 'scripts/wired-motion-check.cjs' if args.motion_only else 'scripts/react-browser-check.cjs'
        run(['node', script], env=env)
        if not args.layout_only and not args.format_only and not args.motion_only and not args.queries_only and not args.benchmark_only and not args.contactos_only and not args.simulador_only:
            stop(process)
            process = app(env, port, ROOT / 'docs/evidencias/visual.log', provider='ollama')
            env['NAVI_BOT_ONLY'] = '1'
            run(['node', 'scripts/react-browser-check.cjs'], env=env)
    finally:
        stop(sim_process)
        stop(web_process)
        stop(process)
        subprocess.run(['pg_ctl', '-D', str(folder / 'pg/data'), '-m', 'fast', '-w', 'stop'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
