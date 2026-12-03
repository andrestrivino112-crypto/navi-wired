#!/usr/bin/env python3
"""Red social, adjuntos, permisos y persistencia con PostgreSQL desechable."""
import concurrent.futures
import io
import json
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import wave
import zlib
from support import ROOT,postgres,database,app,stop,run,free_port,frontend
from verify import Client,check,results

out=ROOT/'docs/evidencias'
def png():
    def part(kind,data): return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data))
    return b'\x89PNG\r\n\x1a\n'+part(b'IHDR',struct.pack('>IIBBBBB',64,32,8,2,0,0,0))+part(b'IDAT',zlib.compress((b'\0'+b'\x22\x88\xdd'*64)*32))+part(b'IEND',b'')
def wav(seconds=1):
    data=io.BytesIO()
    with wave.open(data,'wb') as f:
        f.setnchannels(1);f.setsampwidth(2);f.setframerate(16000);f.writeframes(b'\0\0'*int(16000*seconds))
    return data.getvalue()

def main():
  with tempfile.TemporaryDirectory(prefix='navi-social-') as temporary:
    folder=Path(temporary);env=database(postgres(folder/'pg'),'navi_social');port=free_port();backend_port=free_port()
    shutil.copy2(ROOT/'backend/target/navi-wired-1.0.0.jar',folder/'app.jar');env['NAVI_APP_JAR']=str(folder/'app.jar')
    process=None;web_process=None
    try:
      (out/'social.log').write_text('');process=app(env,backend_port,out/'social.log');web_process=frontend(backend_port,port,out/'social.log')
      a,b,c=Client(port),Client(port),Client(port);ua=a.register('amiga');ub=b.register('amigo');uc=c.register('tercera')
      anon=Client(port);anon.request('GET','/api/amigos',expected=401,name='Amigos requieren sesión')
      people,_,_=a.request('GET','/api/usuarios?buscar=am',name='Buscar cuentas por alias')
      check(all('correo' not in p and 'password' not in str(p) for p in people),'No exponer correo ni contraseñas')
      check([p['alias'] for p in people]==['amigo'],'Excluir cuenta propia y buscar alias')
      discover,_,_=a.request('GET','/api/usuarios',name='Descubrir cuentas sin escribir un alias')
      check([p['alias'] for p in discover]==['amigo','tercera'],'Directorio inicial real, sin la cuenta propia')
      contains,_,_=a.request('GET','/api/usuarios?buscar=mig',name='Buscar una parte del alias')
      check([p['alias'] for p in contains]==['amigo'],'Búsqueda parcial parametrizada')
      a.request('POST','/api/amigos',{'alias':'amiga'},400,'No agregarse a sí misma')
      a.request('POST','/api/amigos',{'alias':'no_existe'},404,'No agregar cuenta inexistente')
      a.request('POST','/api/amigos',{'alias':'amigo'},403,'Amistad exige CSRF',csrf=False)
      f,_,_=a.request('POST','/api/amigos',{'alias':'amigo'},201,'Crear solicitud real')
      fid=f['id'];base=f'/api/conversaciones/{fid}'
      a.request('POST','/api/amigos',{'alias':'amigo'},409,'No duplicar solicitud')
      b.request('POST','/api/amigos',{'alias':'amiga'},409,'No duplicar solicitud inversa')
      a.request('PUT',f'/api/amigos/{fid}',{'estado':'aceptada'},403,'Emisor no acepta su propia solicitud')
      c.request('PUT',f'/api/amigos/{fid}',{'estado':'aceptada'},403,'Tercera cuenta no acepta solicitud ajena')
      a.request('POST',base+'/mensajes',{'contenido':'antes'},403,'No escribir antes de aceptar')
      b.request('PUT',f'/api/amigos/{fid}',{'estado':'aceptada'},name='Aceptar amistad con PUT')
      m,_,_=a.request('POST',base+'/mensajes',{'contenido':'Hola, este mensaje se guarda en PostgreSQL.','emisorId':uc['id']},201,'Enviar texto privado con POST')
      check(m['emisorId']==ua['id'],'Emisor deriva de sesión')
      b.request('POST',base+'/mensajes',{'contenido':'¡Recibido!'},201,'Responder desde otra sesión')
      c.request('GET',base+'/mensajes',expected=403,name='Historial privado frente a terceros')
      c.request('POST',base+'/mensajes',{'contenido':'intrusión'},403,'Tercero no envía mensajes')
      b.request('PUT',f'/api/mensajes/{m["id"]}',{'contenido':'intrusión'},403,'No editar texto ajeno')
      edited,_,_=a.request('PUT',f'/api/mensajes/{m["id"]}',{'contenido':'Texto editado mediante PUT.'},name='Editar texto propio con PUT')
      check(edited['editadoEn'] and edited['contenido']=='Texto editado mediante PUT.','Texto y fecha editados')
      a.request('POST',base+'/mensajes',{'contenido':' '},400,'Rechazar mensaje vacío')
      a.request('POST',base+'/mensajes',{'contenido':'x'*4001},400,'Límite de texto privado')
      pic,_,_=a.request('POST',base+'/fotos',png(),201,'Foto PNG real guardada en BYTEA',content_type='image/png')
      a.request('POST',base+'/fotos',b'no-es-png',400,'Rechazar foto falsa',content_type='image/png')
      a.request('POST',base+'/fotos',b'<svg/>',415,'Rechazar SVG',content_type='image/svg+xml')
      a.request('POST',base+'/voz',b'no-es-audio',400,'Rechazar audio falso',content_type='audio/webm')
      voice,_,_=a.request('POST',base+'/voz',wav(),201,'Audio WAV real convertido y guardado',content_type='audio/wav')
      check(voice['mime']=='audio/mp4' and 900<voice['duracionMs']<1200,'Audio AAC/MP4 y duración calculada en servidor')
      a.request('POST',base+'/voz',wav(62),400,'Rechazar audio mayor a 60 segundos',content_type='audio/wav')
      a.request('PUT',f'/api/mensajes/{pic["id"]}',{'contenido':'foto'},400,'No convertir foto en texto mediante PUT')
      for file in (pic,voice):
        _,headers,data=b.request('GET',file['archivoUrl'],name='Destinatario puede abrir adjunto')
        check(headers['Content-Type']==file['mime'] and len(data)>100,'Contenido real persistido')
        c.request('GET',file['archivoUrl'],expected=403,name='Terceros no abren adjuntos')
        anon.request('GET',file['archivoUrl'],expected=401,name='Adjunto requiere sesión')
        req=__import__('urllib.request',fromlist=['Request']).Request(b.base+file['archivoUrl'],headers={'Range':'bytes=0-9'})
        with b.opener.open(req) as ranged:
          check(ranged.status==206 and len(ranged.read())==10 and ranged.headers['Content-Range'].startswith('bytes 0-9/'),'Rangos de reproducción correctos')
      unread,_,_=b.request('GET','/api/amigos',name='Contar mensajes sin leer')
      check(unread[0]['sinLeer']==3,'Solo cuenta mensajes recibidos')
      b.request('PUT',base+'/lectura',{'hastaId':voice['id']},204,'Confirmar lectura con PUT')
      unread,_,_=b.request('GET','/api/amigos',name='Lecturas persistidas')
      check(unread[0]['sinLeer']==0,'Contador leído actualizado')
      sql="SELECT a.id,u.alias AS solicitante,v.alias AS destinatario,a.estado FROM amistad a JOIN usuario u ON u.id=a.solicitante_id JOIN usuario v ON v.id=a.destinatario_id; SELECT id,amistad_id,emisor_id,tipo,contenido,mime,octet_length(adjunto) AS bytes,duracion_ms,editado_en IS NOT NULL AS editado,leido_en IS NOT NULL AS leido FROM mensaje_directo ORDER BY id;"
      with (out/'social-postgresql.txt').open('w') as output: run(['psql','-d','navi_social','-c',sql],env=env,stdout=output)
      stop(process);process=app(env,backend_port,out/'social.log');b=Client(port);b.session()
      login,_,_=b.request('POST','/api/auth/login',{'correo':'amigo@test.local','password':'Clave-segura-2026'},name='Entrar tras reinicio');b.csrf=login['csrf']
      history,_,_=b.request('GET',base+'/mensajes',name='Mensajes sobreviven al reinicio')
      check(len(history['mensajes'])==4 and history['mensajes'][0]['contenido']==edited['contenido'],'Persisten texto, edición y adjuntos')
      b.request('GET',voice['archivoUrl'],name='Audio sobrevive al reinicio')
      b.request('DELETE',f'/api/amigos/{fid}',expected=204,name='Quitar amistad sin borrar historial')
      b.request('POST',base+'/mensajes',{'contenido':'después'},403,'Sin envíos después de quitar amistad')
      b.request('GET',base+'/mensajes',name='Conservar historial de participantes')
      b.request('GET',voice['archivoUrl'],name='Conservar archivos de participantes')
      newfriend,_,_=b.request('POST','/api/amigos',{'alias':'amiga'},201,'Nueva solicitud tras quitar amistad')
      check(newfriend['id']==fid,'La amistad recupera el mismo historial')
      (out/'social-http-results.json').write_text(json.dumps({'resultado':'APROBADO','comprobacionesHTTP':len(results),'pruebas':results},ensure_ascii=False,indent=2)+'\n')
      print('APROBADO:',len(results),'solicitudes HTTP, archivos reales y persistencia.',flush=True)
    finally:
      stop(web_process);stop(process);subprocess.run(['pg_ctl','-D',str(folder/'pg/data'),'-m','fast','-w','stop'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
if __name__=='__main__': main()
