#!/usr/bin/env python3
"""Ejecuta la colección Postman mediante Newman contra PostgreSQL desechable."""
from pathlib import Path
import json
import shutil
import subprocess
import tempfile
from support import ROOT,postgres,database,app,stop,run,free_port
out=ROOT/'docs/evidencias'
newman=ROOT/'.runtime/postman-tools/node_modules/.bin/newman'
if not newman.exists(): raise SystemExit('Instala la herramienta de prueba: npm install --prefix .runtime/postman-tools newman@6.2.3 --no-audit --no-fund')
with tempfile.TemporaryDirectory(prefix='navi-postman-') as temporary:
    folder=Path(temporary);env=database(postgres(folder/'pg'),'navi_postman');port=free_port();process=None
    shutil.copy2(ROOT/'backend/target/navi-wired-1.0.0.jar',folder/'app.jar');env['NAVI_APP_JAR']=str(folder/'app.jar')
    try:
        (out/'postman-server.log').write_text('');process=app(env,port,out/'postman-server.log')
        with (out/'postman-newman.log').open('w') as log:
            run([str(newman),'run',str(ROOT/'docs/postman/navi-wired.postman_collection.json'),'--folder','Recorrido JSON verificable','--env-var',f'baseUrl=http://127.0.0.1:{port}','--bail','--reporters','cli'],stdout=log,stderr=subprocess.STDOUT)
        with (out/'postman-postgresql.txt').open('w') as sql:
            run(['psql','-d','navi_postman','-P','pager=off','-f',str(ROOT/'docs/consultas-social.sql')],env=env,stdout=sql)
        count=subprocess.check_output(['psql','-d','navi_postman','-Atc',"SELECT (SELECT count(*) FROM cliente),(SELECT count(*) FROM amistad WHERE estado='aceptada'),(SELECT count(*) FROM mensaje_directo WHERE editado_en IS NOT NULL)"],env=env,text=True).strip()
        assert count=='1|1|1',count
        (out/'postman-results.json').write_text(json.dumps({'resultado':'APROBADO','herramienta':'Newman 6.2.3','coleccion':'docs/postman/navi-wired.postman_collection.json','solicitudes':32,'postgresql':{'contactos':1,'amistadesAceptadas':1,'mensajesEditados':1},'evidencia':'postman-postgresql.txt'},indent=2)+'\n')
        print('APROBADO: colección Postman, 32 solicitudes y cambios comprobados por SQL.',flush=True)
    finally:
        stop(process);subprocess.run(['pg_ctl','-D',str(folder/'pg/data'),'-m','fast','-w','stop'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
