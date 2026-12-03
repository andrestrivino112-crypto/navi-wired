"""Ollama local, sin instalar servicios ni modificar la configuración del sistema."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import time
import urllib.request
from support import ROOT

FOLDER = ROOT / '.runtime/ollama'
CONFIG = FOLDER / 'config.json'
URL = 'http://127.0.0.1:11434'
MODEL = 'qwen3:1.7b'

def api(path):
    with urllib.request.urlopen(URL + path, timeout=2) as response:
        return json.load(response)

def environment():
    env = os.environ.copy()
    env.update(OLLAMA_HOST='127.0.0.1:11434', OLLAMA_MODELS=str(FOLDER / 'models'),
               OLLAMA_NUM_PARALLEL='1', OLLAMA_MAX_LOADED_MODELS='1')
    return env

def ensure_running():
    try:
        api('/api/tags')
        return
    except (OSError, ValueError):
        pass
    if not shutil.which('ollama'):
        raise RuntimeError('Ollama no está instalado. Consulte README.md.')
    FOLDER.mkdir(parents=True, exist_ok=True)
    with (FOLDER / 'server.log').open('ab') as log:
        process = subprocess.Popen(['ollama', 'serve'], env=environment(), stdout=log,
                                   stderr=log, start_new_session=True)
    (FOLDER / 'server.pid').write_text(str(process.pid))
    for _ in range(60):
        try:
            api('/api/tags')
            return
        except (OSError, ValueError):
            if process.poll() is not None:
                break
            time.sleep(.25)
    raise RuntimeError('Ollama no respondió. Consulte .runtime/ollama/server.log')

def configure(env):
    if CONFIG.exists() and 'CHAT_PROVIDER' not in os.environ:
        model = json.loads(CONFIG.read_text())['model']
        env.update(CHAT_PROVIDER='ollama', OLLAMA_URL=URL, OLLAMA_MODEL=model)
        try:
            ensure_running()
        except RuntimeError as error:
            print(f'{error} Echo usará su alternativa por reglas.', flush=True)

if __name__ == '__main__':
    ensure_running()
    print(f'Descargando {MODEL} (~1.4 GB), una sola vez. Registro: .runtime/ollama/pull.log', flush=True)
    with (FOLDER / 'pull.log').open('w') as log:
        subprocess.run(['ollama', 'pull', MODEL], env=environment(), stdout=log, stderr=log, check=True)
    CONFIG.write_text(json.dumps({'model': MODEL}, indent=2) + '\n')
    print('IA local preparada. El arranque habitual la reutilizará.', flush=True)
