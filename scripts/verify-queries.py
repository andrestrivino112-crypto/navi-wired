#!/usr/bin/env python3
"""DTO, SQL dinámico MyBatis, filtros y paginación con PostgreSQL desechable."""
import json
import shutil
import subprocess
import tempfile
from pathlib import Path
from urllib.parse import urlencode
from support import ROOT, postgres, database, app, stop, run, free_port
from verify import Client, check, results

out=ROOT/'docs/evidencias'
def get(client,path,**params):
    return client.request('GET',path+'?'+urlencode(params),name='Consulta SQL parametrizada')

with tempfile.TemporaryDirectory(prefix='navi-queries-') as temporary:
    folder=Path(temporary)
    pg=postgres(folder/'pg')
    process=None
    try:
        env=database(pg,'navi_queries')
        shutil.copy2(ROOT/'backend/target/navi-wired-1.0.0.jar',folder/'app.jar')
        env['NAVI_APP_JAR']=str(folder/'app.jar')
        port=free_port();process=app(env,port,out/'queries.log')
        a,b=Client(port),Client(port)
        ua=a.register('consulta_a');ub=b.register('consulta_b')
        check('password' not in ua and 'passwordHash' not in ua,'UsuarioResponse no expone credenciales')
        sql=f"""
        INSERT INTO cliente(nombre,apellido,correo,telefono,origen_id)
        SELECT 'Nombre'||lpad(n::text,2,'0'),'Apellido'||lpad(n::text,2,'0'),'persona'||n||'@query.test',n::text,(SELECT id FROM origen WHERE codigo='NAVI')
        FROM generate_series(1,75) n;
        INSERT INTO publicacion(usuario_id,contenido)
        SELECT CASE WHEN n%2=0 THEN {ua['id']} ELSE {ub['id']} END,'Mensaje '||lpad(n::text,2,'0')
        FROM generate_series(1,25) n;
        INSERT INTO usuario(alias,correo,password_hash)
        SELECT 'persona'||lpad(n::text,2,'0'),'cuenta'||n||'@query.test','hash-exclusivo-de-prueba'
        FROM generate_series(1,34) n;
        """
        run(['psql','-d','navi_queries','-v','ON_ERROR_STOP=1','-c',sql],env=pg,stdout=subprocess.DEVNULL)
        legacy,_,_=a.request('GET','/api/clientes',name='Contrato académico sin parámetros conserva array completo')
        check(len(legacy)==75 and set(legacy[0])=={'id','nombre','apellido','correo','telefono','origen','origenNombre','codigoExterno'},'ClienteResponse conserva contrato')
        first,h,_=get(a,'/api/clientes',pagina=1,tamano=10)
        check(len(first)==10 and h['X-Total-Clientes']=='75' and h['X-Total-Paginas']=='8' and h['X-Hay-Siguiente']=='true','Metadatos reales del COUNT SQL')
        last,h,_=get(a,'/api/clientes',pagina=8,tamano=10)
        check(len(last)==5 and h['X-Hay-Siguiente']=='false','Última página parcial')
        outside,h,_=get(a,'/api/clientes',pagina=99,tamano=10)
        check(outside==[] and h['X-Total-Resultados']=='75','Página fuera de rango conserva total')
        ids=[]
        for page in range(1,5):
            values,_,_=get(a,'/api/clientes',pagina=page,tamano=20)
            ids.extend(item['id'] for item in values)
        check(len(ids)==len(set(ids))==75,'Páginas estables sin registros repetidos ni perdidos')
        for field,value in [('nombre','nombre50'),('apellido','apellido50'),('correo','persona50@query.test'),('telefono','50')]:
            values,h,_=get(a,'/api/clientes',buscar=value,campo=field,pagina=1,tamano=10)
            check(len(values)==1 and values[0]['nombre']=='Nombre50' and h['X-Total-Resultados']=='1','choose selecciona el campo correcto')
        values,_,_=get(a,'/api/clientes',orden='nombre',direccion='desc',pagina=1,tamano=1)
        check(values[0]['nombre']=='Nombre75','Orden dinámico descendente')
        for literal in ("x' OR 1=1 --",'%','_'):
            values,_,_=get(a,'/api/clientes',buscar=literal,pagina=1,tamano=10)
            check(values==[],'Valores son literales enlazados, no SQL ni comodines')
        for query in ({'pagina':0},{'pagina':-1},{'pagina':'99999999999999'},{'tamano':0},{'tamano':101},{'orden':'id; DROP TABLE cliente'},{'direccion':'asc; DELETE FROM cliente'},{'campo':'otro'}):
            a.request('GET','/api/clientes?'+urlencode(query),expected=400,name='Parámetro inválido rechazado antes del SQL')
        a.request('GET','/api/clientes?pagina=1&pagina=2',expected=400,name='Parámetro duplicado rechazado')
        post,_,_=a.request('POST','/api/publicaciones',{'contenido':'Publicación para DTO y reacción'},201,'DTO Request/Response de publicación')
        a.request('PUT',f'/api/publicaciones/{post["id"]}/reaccion',{'tipo':'like'},name='Reacción propia para filtrar')
        b.request('PUT',f'/api/publicaciones/{post["id"]}/reaccion',{'tipo':'dislike'},name='Reacción ajena distinta')
        values,h,_=get(a,'/api/publicaciones',reaccion='like',pagina=1,tamano=5)
        check(len(values)==1 and values[0]['miReaccion']=='like' and values[0]['likes']==1 and values[0]['dislikes']==1,'Filtro utiliza reacción del lector y totales completos')
        values,h,_=get(a,'/api/publicaciones',reaccion='dislike',pagina=1,tamano=5)
        check(values==[],'No filtra por la reacción de otro usuario')
        values,h,_=get(b,'/api/publicaciones',reaccion='dislike',pagina=1,tamano=5)
        check(len(values)==1 and values[0]['miReaccion']=='dislike','Mismo mapper mantiene aislamiento por sesión')
        values,h,_=get(a,'/api/publicaciones',autorId=ua['id'],orden='likes',pagina=1,tamano=100)
        check(all(item['usuarioId']==ua['id'] for item in values) and values[0]['id']==post['id'],'Filtro autor y orden por likes')
        legacy,_,_=a.request('GET','/api/publicaciones',name='Respuesta histórica comparable al mapper')
        values,_,_=get(a,'/api/publicaciones',pagina=1,tamano=1)
        check(values[0]==legacy[0],'ResultMap conserva timestamps ISO, avatar, contadores y campos')
        values,h,_=get(a,'/api/publicaciones',buscar='mensaje 0',pagina=1,tamano=3)
        check(len(values)==3 and h['X-Total-Resultados']=='9','Filtra antes de aplicar LIMIT/OFFSET')
        a.request('GET','/api/publicaciones?reaccion=otro',expected=400,name='Reacción de consulta inválida')
        a.request('GET','/api/publicaciones?autorId=-1',expected=400,name='Autor de consulta inválido')
        a.request('GET','/api/publicaciones?orden=likes%3BDROP',expected=400,name='Orden del muro no interpola SQL')
        people=[]
        for page in range(1,4):
            values,h,_=get(a,'/api/usuarios',buscar='persona',pagina=page,tamano=12)
            people.extend(item['alias'] for item in values)
            check(h['X-Total-Resultados']=='34','COUNT de personas excluye la sesión')
            check(all(set(item)=={'id','alias','descripcion','avatarUrl'} for item in values),'PersonaResponse no expone correo/hash')
        check(len(people)==len(set(people))==34,'Directorio paginado sin truncar a las primeras 12 personas')
        values,_,_=get(a,'/api/usuarios',buscar="xx' OR '1'='1",pagina=1,tamano=12)
        check(values==[],'Búsqueda de personas parametrizada')
        with (out/'queries-postgresql.txt').open('w') as log:
            run(['psql','-d','navi_queries','-c','SELECT count(*) AS clientes FROM cliente; SELECT id,nombre FROM cliente ORDER BY id LIMIT 5 OFFSET 70; SELECT count(*) AS publicaciones FROM publicacion;'],env=pg,stdout=log)
        (out/'queries-results.json').write_text(json.dumps({'resultado':'APROBADO','comprobaciones':results,'base':'PostgreSQL temporal con fixtures explícitos; no usa la base personal','mappers':'ClienteConsultaMapper, PublicacionConsultaMapper, PersonaConsultaMapper','seguridad':'Parámetros enlazados, orden permitido, límites y parámetros duplicados validados'},ensure_ascii=False,indent=2))
        print('APROBADO: DTO, MyBatis, filtros, paginación SQL, orden y entradas maliciosas.',flush=True)
    finally:
        stop(process)
        subprocess.run(['pg_ctl','-D',str(folder/'pg/data'),'-m','fast','-w','stop'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
