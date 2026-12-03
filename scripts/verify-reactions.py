#!/usr/bin/env python3
"""Reacciones por HTTP y SQL, con PostgreSQL desechable y reinicio real."""
import json
import shutil
import subprocess
import tempfile
from pathlib import Path
from support import ROOT, postgres, database, app, stop, run, free_port
from verify import Client, check, results

out = ROOT / 'docs/evidencias'

def votes(value, likes, dislikes, mine):
    check((value['likes'], value['dislikes'], value['miReaccion']) == (likes, dislikes, mine), 'Contadores y reacción personal: ' + str(value))

with tempfile.TemporaryDirectory(prefix='navi-reactions-') as temporary:
    folder = Path(temporary)
    pg = postgres(folder / 'pg')
    process = None
    try:
        env = database(pg, 'navi_reactions')
        shutil.copy2(ROOT / 'backend/target/navi-wired-1.0.0.jar', folder / 'app.jar')
        env['NAVI_APP_JAR'] = str(folder / 'app.jar')
        port = free_port()
        process = app(env, port, out / 'reactions.log')
        a, b, stranger = Client(port), Client(port), Client(port)
        stranger.request('GET', '/api/publicaciones', expected=401, name='Sin sesión no se consulta el muro')
        a.register('likes_alba'); b.register('likes_bruno')
        post, _, _ = a.request('POST', '/api/publicaciones', {'contenido': 'Publicación con votos persistentes'}, 201, 'Publicación con contadores iniciales')
        votes(post, 0, 0, None)
        route = f'/api/publicaciones/{post["id"]}/reaccion'
        stranger.request('PUT', route, {'tipo': 'like'}, 401, 'No se vota sin sesión')
        a.request('PUT', route, {'tipo': 'like'}, 403, 'El voto exige CSRF', csrf=False)
        for value in ('LIKE', 'corazon', '', 1):
            a.request('PUT', route, {'tipo': value}, 400, 'Tipo de reacción inválido')
        a.request('PUT', route, b'{"tipo":', 400, 'JSON roto')
        a.request('PUT', route, b'like', 415, 'Reacción exige JSON', content_type='text/plain')
        for invalid in ('0', 'abc', '9223372036854775808'):
            a.request('PUT', f'/api/publicaciones/{invalid}/reaccion', {'tipo': 'like'}, 400, 'Id de reacción inválido')
        a.request('PUT', '/api/publicaciones/9223372036854775807/reaccion', {'tipo': 'like'}, 404, 'No se vota una publicación inexistente')
        for index in range(2):
            voted, _, _ = a.request('PUT', route, {'tipo': 'like'}, name='Like idempotente ' + str(index))
            votes(voted, 1, 0, 'like')
        voted, _, _ = b.request('PUT', route, {'tipo': 'dislike'}, name='Dislike de otra persona')
        votes(voted, 1, 1, 'dislike')
        feed, _, _ = a.request('GET', '/api/publicaciones', name='El GET conserva la reacción del lector')
        votes(feed[0], 1, 1, 'like')
        voted, _, _ = a.request('PUT', route, {'tipo': 'dislike'}, name='Cambiar de like a dislike')
        votes(voted, 0, 2, 'dislike')
        voted, _, _ = b.request('PUT', route, {'tipo': None}, name='Quitar solo mi reacción con null')
        votes(voted, 0, 1, None)
        voted, _, _ = b.request('PUT', route, {'tipo': 'like', 'usuarioId': 999999}, name='El autor del voto se obtiene de la sesión')
        votes(voted, 1, 1, 'like')
        b.request('PUT', f'/api/publicaciones/{post["id"]}', {'contenido': 'Ajena'}, 403, 'Reaccionar no autoriza a editar publicaciones ajenas')
        with open(out / 'reactions-postgresql.txt', 'w') as output:
            run(['psql', '-d', 'navi_reactions', '-c', 'SELECT r.publicacion_id,u.alias,r.tipo FROM publicacion_reaccion r JOIN usuario u ON u.id=r.usuario_id ORDER BY u.alias;'], env=pg, stdout=output)
        stop(process)
        process = app(env, port, out / 'reactions.log')
        for client, alias, mine in ((a, 'likes_alba', 'dislike'), (b, 'likes_bruno', 'like')):
            client.session()
            session, _, _ = client.request('POST', '/api/auth/login', {'correo': alias + '@test.local', 'password': 'Clave-segura-2026'}, name='Acceso tras reinicio real')
            client.csrf = session['csrf']
            feed, _, _ = client.request('GET', '/api/publicaciones', name='Persistencia SQL tras reinicio')
            votes(feed[0], 1, 1, mine)
        voted, _, _ = b.request('DELETE', route, name='DELETE quita la reacción propia')
        votes(voted, 0, 1, None)
        voted, _, _ = b.request('DELETE', route, name='Quitar de nuevo es idempotente')
        votes(voted, 0, 1, None)
        a.request('DELETE', f'/api/publicaciones/{post["id"]}', expected=204, name='Borrar publicación y reacciones asociadas')
        remaining = subprocess.check_output(['psql', '-d', 'navi_reactions', '-Atc', 'SELECT count(*) FROM publicacion_reaccion'], env=pg, text=True).strip()
        check(remaining == '0', 'ON DELETE CASCADE elimina los votos')
        a.request('DELETE', route, expected=404, name='No se reacciona al post eliminado')
        (out / 'reactions-results.json').write_text(json.dumps({'resultado': 'APROBADO', 'comprobaciones': results, 'persistencia': 'Reinicio real del servidor y SQL PostgreSQL', 'base': 'Temporal, no usa datos personales'}, ensure_ascii=False, indent=2))
    finally:
        stop(process)
        subprocess.run(['pg_ctl', '-D', str(folder / 'pg/data'), '-m', 'fast', '-w', 'stop'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
