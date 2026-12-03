#!/usr/bin/env python3
"""Contratos REST/Servlet de usuarios: sesión, SQL real, paginación y lectura sin cambios."""
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
from urllib.parse import urlencode
from support import ROOT, postgres, database, app, stop, free_port
from verify import Client, check, results

out = ROOT / 'docs/evidencias'
routes = ['/api/benchmark/usuarios/rest', '/api/benchmark/usuarios/servlet']

with tempfile.TemporaryDirectory(prefix='navi-benchmark-') as temporary:
    folder = Path(temporary)
    pg = postgres(folder / 'pg')
    process = None
    try:
        env = database(pg, 'navi_benchmark')
        shutil.copy2(ROOT / 'backend/target/navi-wired-1.0.0.jar', folder / 'app.jar')
        env['NAVI_APP_JAR'] = str(folder / 'app.jar')
        port = free_port()
        process = app(env, port, out / 'benchmark-api.log')
        guest = Client(port)
        for route in routes:
            guest.request('GET', route, expected=401, name='Benchmark exige sesión')
        user = Client(port)
        owner = user.register('benchmark_owner')
        for route in routes:
            data, _, _ = user.request('GET', route, name='Sin otros usuarios')
            check(data == {'elementos': [], 'total': 0, 'pagina': 1, 'tamano': 12}, 'Colección vacía y paginación predeterminada')
        subprocess.run(['psql', '-d', 'navi_benchmark', '-v', 'ON_ERROR_STOP=1', '-c', """
            INSERT INTO usuario(alias,correo,password_hash,descripcion)
            SELECT 'bench_'||lpad(n::text,3,'0'), 'bench'||n||'@test.local',
                   'fixture-no-login', 'Perfil de prueba '||n FROM generate_series(1,55) n;
        """], env=pg, check=True, stdout=subprocess.DEVNULL)
        before = subprocess.check_output(['psql', '-d', 'navi_benchmark', '-Atc',
            'SELECT row_to_json(u)::text FROM usuario u ORDER BY id'], env=pg)
        evidence = []
        for params, expected_size, total in [
            ({'tamano': 20, 'pagina': 1, 'orden': 'id'}, 20, 55),
            ({'tamano': 20, 'pagina': 3, 'orden': 'id'}, 15, 55),
            ({'tamano': 20, 'pagina': 4}, 0, 55),
            ({'tamano': 100}, 55, 55),
            ({'buscar': '@bench_00', 'tamano': 5, 'orden': 'alias', 'direccion': 'desc'}, 5, 9),
            ({'buscar': "xx' OR 1=1 --"}, 0, 0),
        ]:
            pair = []
            for route in routes:
                data, headers, raw = user.request('GET', route + '?' + urlencode(params), name='Consulta equivalente y paginada')
                check(len(data['elementos']) == expected_size and data['total'] == total, 'COUNT y LIMIT/OFFSET reales')
                check('application/json' in headers['Content-Type'] and headers['Cache-Control'] == 'no-store', 'JSON sin caché HTTP')
                for item in data['elementos']:
                    check(set(item) == {'id', 'alias', 'descripcion', 'avatarUrl'} and item['id'] != owner['id'], 'Únicamente DTO público y sin cuenta propia')
                pair.append(data)
                evidence.append({'ruta': route, 'parametros': params, 'estado': 200, 'bytes': len(raw), 'respuesta': data})
            check(pair[0] == pair[1], 'Respuestas REST/Servlet idénticas')
        for query in ['tamano=0', 'tamano=101', 'pagina=0', 'pagina=1&pagina=2',
                      'orden=correo', 'direccion=DROP', 'buscar=a']:
            for route in routes:
                user.request('GET', route + '?' + query, expected=400, name='Parámetro inválido rechazado')
        after = subprocess.check_output(['psql', '-d', 'navi_benchmark', '-Atc',
            'SELECT row_to_json(u)::text FROM usuario u ORDER BY id'], env=pg)
        check(before == after, 'Benchmark no modifica usuarios')
        user.request('GET', '/api/usuarios?pagina=1&tamano=20', name='Directorio original sigue funcionando')
        (out / 'benchmark-api-results.json').write_text(json.dumps({
            'entorno': 'Spring Boot y PostgreSQL desechable; no usa datos personales',
            'pruebas': results, 'respuestas': evidence, 'sinModificaciones': True,
        }, ensure_ascii=False, indent=2) + '\n')
        print(f'OK · {len(results)} peticiones verificadas; datos equivalentes, sin escrituras.', flush=True)
    finally:
        stop(process)
        subprocess.run(['pg_ctl', '-D', str(folder / 'pg/data'), '-m', 'fast', '-w', 'stop'],
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
