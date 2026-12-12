#!/usr/bin/env python3
"""Ejecutor de pruebas con PostgreSQL desechable + Maven (+ arranque real opcional)."""
import argparse
import subprocess
import sys
import tempfile
from pathlib import Path
from support import ROOT, postgres, database, app, stop, run, free_port

RECURSOS = ROOT / 'backend/src/main/resources'
PRUEBAS_POR_DEFECTO = '*Externo*Test,EsquemaBdTest,BdSqlTest'


def sql(env, base, archivo):
    run(['psql', '-d', base, '-v', 'ON_ERROR_STOP=1', '-q', '-f', str(archivo)], env=env, stdout=subprocess.DEVNULL)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--prueba', default=PRUEBAS_POR_DEFECTO, help='patrón de -Dtest de Maven')
    parser.add_argument('--arranque', action='store_true', help='compila el JAR y comprueba que Spring carga el esquema nuevo')
    args = parser.parse_args()
    proceso = None
    with tempfile.TemporaryDirectory(prefix='navi-externo-') as temporal:
        carpeta = Path(temporal)
        pg_env = postgres(carpeta / 'pg')
        try:
            junit = database(pg_env, 'navi_junit')
            sql(pg_env, 'navi_junit', RECURSOS / 'schema.sql')
            junit.update(TEST_DB_URL=junit['DB_URL'], TEST_DB_USER=junit['DB_USER'], TEST_DB_PASSWORD=junit['DB_PASSWORD'])
            registro = carpeta / 'maven.log'
            print(f'Maven: -Dtest={args.prueba}', flush=True)
            with open(registro, 'w') as salida:
                resultado = subprocess.run([str(ROOT / 'mvnw'), '--batch-mode', 'test', f'-Dtest={args.prueba}',
                                            '-Dsurefire.failIfNoSpecifiedTests=false'],
                                           cwd=ROOT, env=junit, stdout=salida, stderr=subprocess.STDOUT)
            lineas = registro.read_text().splitlines()
            for linea in lineas:
                if 'Tests run:' in linea or 'FAIL' in linea or 'ERROR' in linea or 'BUILD' in linea:
                    print(linea)
            if resultado.returncode:
                print('\n'.join(lineas[-40:]))
                return resultado.returncode
            if args.arranque:
                run([str(ROOT / 'mvnw'), '--batch-mode', '-q', '-DskipTests', 'package'], stdout=subprocess.DEVNULL)
                vacia = {**database(pg_env, 'navi_arranque'), 'NAVI_SEMILLA': 'data'}
                proceso = app(vacia, free_port(), carpeta / 'app.log')
                for tabla in ('origen', 'cliente', 'usuario', 'amistad'):
                    filas = int(subprocess.check_output(['psql', '-d', 'navi_arranque', '-Atc', f'SELECT count(*) FROM {tabla}'], env=pg_env, text=True).strip())
                    print(f'{tabla}: {filas} filas tras el arranque')
                    if filas < 5:
                        return 1
            return 0
        finally:
            stop(proceso)
            subprocess.run(['pg_ctl', '-D', str(carpeta / 'pg/data'), '-m', 'fast', '-w', 'stop'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


if __name__ == '__main__':
    sys.exit(main())
