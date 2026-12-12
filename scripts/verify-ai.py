#!/usr/bin/env python3
"""Inferencia real de Ollama con PostgreSQL desechable; no descarga modelos."""
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
import time
from local_ai import MODEL, URL, api
from support import ROOT, postgres, database, app, stop, run, free_port
from verify import Client, check

models = api('/api/tags')['models']
installed = next((model for model in models if model['name'] == MODEL), None)
if not installed:
    raise SystemExit('Prepare antes el modelo: python3 scripts/local_ai.py')
evidence = ROOT / 'docs/evidencias'
samples = []
with tempfile.TemporaryDirectory(prefix='navi-ai-') as temporary:
    folder = Path(temporary)
    env = database(postgres(folder / 'pg'), 'navi_ai')
    shutil.copy2(ROOT / 'backend/target/navi-wired-1.0.0.jar', folder / 'app.jar')
    env['NAVI_APP_JAR'] = str(folder / 'app.jar')
    process = None
    try:
        port = free_port()
        process = app(env, port, evidence / 'ollama-real.log', provider='ollama', ollama_url=URL, ollama_model=MODEL)
        client = Client(port); client.timeout = 135
        user = client.register('aster')
        def ask(text, required):
            start = time.monotonic()
            messages, _, _ = client.request('POST', '/api/chat', {'contenido': text}, 201, 'Inferencia Ollama real')
            answer = messages[-1]
            check(answer['proveedor'] == 'ollama' and not answer['aviso'], 'Debe responder el modelo real, sin alternativa por reglas')
            check(all(value.casefold() in answer['contenido'].casefold() for value in required), 'Respuesta: ' + answer['contenido'])
            samples.append({'pregunta': text, 'respuesta': answer['contenido'], 'proveedor': answer['proveedor'], 'segundos': round(time.monotonic()-start, 2)})
        ask('Me llamo Aster. Estudio ingeniería. Confirma brevemente que entendiste.', ['Aster'])
        # Aleja la declaración de la ventana reciente para probar la memoria explícita.
        sql = f"INSERT INTO chat_mensaje(usuario_id,rol,contenido,proveedor) SELECT {user['id']}, CASE WHEN n%2=0 THEN 'user' ELSE 'assistant' END, 'Turno de prueba sin datos personales '||n, CASE WHEN n%2=0 THEN 'usuario' ELSE 'reglas' END FROM generate_series(1,20) n;"
        run(['psql','-d','navi_ai','-c',sql], env=env, stdout=subprocess.DEVNULL)
        ask('¿Cómo me llamo y qué estudio? Contesta en una sola frase.', ['Aster','ingenier'])
        ask('En Java, ¿qué palabra clave usa una clase para implementar una interfaz? Responde en una frase.', ['implements'])
        state, _, _ = client.request('GET','/api/chat', name='Estado con modelo real')
        check(state['modelo'] == MODEL and state['memoria']['nombre'] == 'Aster', 'Configuración y memoria reales')
        (evidence / 'ollama-real-results.json').write_text(json.dumps({'resultado':'APROBADO','modelo':MODEL,'bytesModelo':installed['size'],'cuantizacion':installed['details']['quantization_level'],'pruebas':samples,'contexto':'Declaración fuera de los últimos 16 mensajes; se recupera desde chat_memoria.'},ensure_ascii=False,indent=2)+'\n')
        print('APROBADO: generación real, memoria fuera del contexto reciente y pregunta Java.', flush=True)
    finally:
        stop(process)
        subprocess.run(['pg_ctl','-D',str(folder/'pg/data'),'-m','fast','-w','stop'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
