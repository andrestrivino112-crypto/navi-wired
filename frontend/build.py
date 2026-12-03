#!/usr/bin/env python3
"""Compila React con Vite solo cuando cambian sus fuentes o dependencias."""
import hashlib
import json
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parent


def fingerprint():
    files = [ROOT / name for name in ('index.html', 'package.json', 'package-lock.json', 'vite.config.js')]
    for folder in ('src', 'public'):
        files.extend(path for path in (ROOT / folder).rglob('*') if path.is_file())
    digest = hashlib.sha256()
    for path in sorted(files):
        digest.update(str(path.relative_to(ROOT)).encode())
        digest.update(path.read_bytes())
    return digest.hexdigest()


def build_if_needed():
    stamp = ROOT / 'dist/.build-stamp.json'
    expected = fingerprint()
    try:
        if json.loads(stamp.read_text()).get('sha256') == expected and (ROOT / 'dist/index.html').exists():
            return
    except (OSError, ValueError):
        pass
    npm = shutil.which('npm')
    if not npm:
        raise SystemExit('El frontend usa React + Vite. Instala Node.js >=22.12 y npm para compilarlo.')
    package_hash = hashlib.sha256((ROOT / 'package-lock.json').read_bytes()).hexdigest()
    dependency_stamp = ROOT / 'node_modules/.navi-package-hash'
    if not dependency_stamp.exists() or dependency_stamp.read_text() != package_hash or not (ROOT / 'node_modules/.bin/vite').exists():
        subprocess.run([npm, 'ci', '--no-audit', '--no-fund'], cwd=ROOT, check=True)
        dependency_stamp.write_text(package_hash)
    print('Compilando frontend React…', flush=True)
    subprocess.run([npm, 'run', 'build'], cwd=ROOT, check=True)
    stamp.write_text(json.dumps({'sha256': expected, 'framework': 'React', 'builder': 'Vite'}) + '\n')


if __name__ == '__main__':
    build_if_needed()
