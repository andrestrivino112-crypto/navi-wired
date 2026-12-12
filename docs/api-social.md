# API de amigos y mensajes

API directa: `http://127.0.0.1:8087`. Frontend y proxy API: `http://127.0.0.1:8086`. La variable `baseUrl` de Postman admite cualquiera de esos dos orígenes; usa el mismo durante todo el recorrido. La API se usa desde el navegador, Postman o cualquier cliente HTTP. Guarda los cambios en PostgreSQL; no utiliza datos en memoria ni localStorage. El directorio `cliente` sigue siendo el módulo académico: crear un contacto no crea una cuenta ni una amistad.

## Sesión y CSRF

1. `GET /api/auth/sesion`: conserva la cookie `JSESSIONID` y copia `csrf` de la respuesta.
2. `POST /api/auth/login`, JSON `{"correo":"tu@correo.com","password":"tu contraseña"}` y cabecera `X-CSRF-Token`.
3. El login devuelve un nuevo `csrf` y renueva la cookie. Usa ese token en cada POST, PUT y DELETE. Postman gestiona la cookie automáticamente; no escribas contraseñas en URLs.

La colección [navi-wired.postman_collection.json](postman/navi-wired.postman_collection.json) automatiza esos pasos. Importa también el [entorno local](postman/local.postman_environment.json). Desde Collection Runner ejecuta **Recorrido JSON verificable** en orden. Crea dos cuentas y datos de demostración con alias únicos, comprueba 32 peticiones y deja esos registros en la base. No ejecutes el recorrido si no quieres crear datos de prueba en esa instancia. Su ejecución de verificación se hizo en una base desechable mediante Newman, no en la base personal.

La carpeta **Archivos manuales** requiere ejecutar primero el recorrido. En **Body → binary** elige un PNG, JPEG o audio compatible y adapta `Content-Type`. No uses form-data: estos endpoints reciben el archivo binario completo. La respuesta proporciona `archivoUrl` para abrirlo con GET y con la misma sesión. La colección no incluye claves reales ni archivos del equipo.

## Filtros y paginación SQL

Contactos, Muro y Personas admiten `pagina`, `tamano`, `buscar`, `orden` y `direccion`, con cabeceras `X-Total-Resultados`, `X-Pagina`, `X-Tamano-Pagina`, `X-Total-Paginas` y `X-Hay-Siguiente`. El JSON se conserva como array. El muro permite además `autorId` y `reaccion=todas|like|dislike|sin-reaccion`; los contadores y el filtro de reacción corresponden al lector autenticado. El directorio académico permite `campo` de búsqueda y filtro por `origen`. Parámetros, límites, ejemplos GET para Postman y compatibilidad de rutas sin parámetros en [consultas-mybatis.md](consultas-mybatis.md). La UI utiliza estas consultas paginadas de MyBatis, sin filtrar una lista completa en el navegador.

## Contratos

| Método | Ruta | Datos y resultado |
| --- | --- | --- |
| GET | `/api/publicaciones` | Sin parámetros: hasta 50 publicaciones. Con parámetros: filtros/paginación SQL de todo el conjunto. Incluye `likes`, `dislikes` y `miReaccion` del lector. |
| POST | `/api/publicaciones` | `{"contenido":"Una señal en la Wired"}` → 201. |
| PUT | `/api/publicaciones/{id}` | `{"contenido":"Señal editada"}` → 200. Solo su autor. |
| DELETE | `/api/publicaciones/{id}` | 204. Solo su autor; elimina las reacciones asociadas. |
| PUT | `/api/publicaciones/{id}/reaccion` | `{"tipo":"like"}`, `{"tipo":"dislike"}` o `{"tipo":null}` → 200 con publicación y contadores actualizados. |
| DELETE | `/api/publicaciones/{id}/reaccion` | 200 con publicación actualizada; quita únicamente la reacción de la sesión actual. Idempotente. |
| GET | `/api/usuarios[?buscar=ali]` | Hasta 12 cuentas sin paginación; con `pagina`/`tamano`, todas las coincidencias por páginas. Excluye la propia cuenta. Búsqueda parcial de al menos 2 caracteres. No devuelve correo ni contraseña. |
| GET | `/api/amigos` | Solicitudes, amistades e historiales existentes; incluye `estado`, `enviada`, `sinLeer`, `ultimoMensaje`. |
| POST | `/api/amigos` | `{"alias":"otra_cuenta"}` → 201 con amistad pendiente. El alias puede comenzar con @. |
| PUT | `/api/amigos/{id}` | `{"estado":"aceptada"}` o `{"estado":"rechazada"}` → 200. Solo el destinatario de la solicitud pendiente. |
| DELETE | `/api/amigos/{id}` | 204. Cancela/quita amistad; conserva los mensajes para los participantes. |
| GET | `/api/conversaciones/{amistadId}/mensajes` | Últimos 50 mensajes en orden ascendente. Respuesta `{mensajes,puedeHaberAnteriores}`. |
| GET | `/api/conversaciones/{amistadId}/mensajes?antes=123` | Hasta 50 mensajes anteriores al id; el cliente permite cargar historial anterior. |
| POST | `/api/conversaciones/{amistadId}/mensajes` | `{"contenido":"Hola"}` → 201. Solo con amistad aceptada; hasta 4000 caracteres. |
| PUT | `/api/mensajes/{id}` | `{"contenido":"Texto corregido"}` → 200. Solo texto propio, con amistad activa; guarda `editadoEn`. |
| POST | `/api/conversaciones/{amistadId}/fotos` | Binario PNG/JPEG, hasta 5 MiB → 201 con mensaje y URL privada. |
| POST | `/api/conversaciones/{amistadId}/voz` | Binario WebM, OGG, MP4/M4A o WAV; hasta 8 MiB y 60 s → 201. |
| GET / HEAD | `/api/mensajes/{id}/archivo` | Foto JPEG o audio MP4/AAC. Solo los dos participantes; admite Range (206) para reproducción. |
| PUT | `/api/conversaciones/{amistadId}/lectura` | `{"hastaId":123}` → 204. Marca únicamente los mensajes recibidos hasta ese id. |

`amistadId` identifica una pareja de cuentas. Las solicitudes inversas tampoco pueden duplicar esa pareja. Quitar una amistad detiene los envíos; una nueva solicitud puede recuperar el mismo historial después de aceptarse. No hay grupos, cifrado de extremo a extremo ni WebSockets: la interfaz actualiza las conversaciones visibles cada tres segundos y conserva los nodos de audio que se están reproduciendo.

Errores JSON: 400 datos/archivo inválido; 401 sin sesión; 403 permisos o CSRF; 404 inexistente; 409 solicitud duplicada/procesamiento ocupado; 413 tamaño excesivo; 415 tipo no admitido; 416 rango inválido; 503 conversión de audio no disponible. El servidor no confía en el autor enviado en JSON.

## Likes y dislikes del muro

En Postman, con la misma cookie y `X-CSRF-Token` del login, usa **PUT** a `{{baseUrl}}/api/publicaciones/1/reaccion` y Body → raw → JSON. Sustituye `1` por una publicación existente. Para dar like:

```json
{"tipo":"like"}
```

Para cambiar a dislike:

```json
{"tipo":"dislike"}
```

La respuesta contiene la publicación completa con `likes`, `dislikes` y `miReaccion`. Repetir el mismo PUT mantiene un solo voto; el cuerpo no acepta otro usuario como autor. Envía `{"tipo":null}` o DELETE a la misma ruta para quitarlo. Tipos distintos producen 400; un post inexistente produce 404. Cualquier cuenta autenticada puede reaccionar, incluida la autora. Las reacciones sobreviven a recargas y reinicios; no cambian los permisos de edición/borrado de la publicación. En la interfaz, **Actualizar** consulta los votos recientes de otras personas.

La tabla PostgreSQL es `publicacion_reaccion`: PK `(publicacion_id,usuario_id)`, `tipo` y `actualizado_en`. El esquema se crea de forma aditiva al iniciar la API; no hay que borrar ni recrear la base. `python3 scripts/verify-reactions.py` comprueba HTTP, CSRF, cambios de voto, reinicio real y filas SQL en una base temporal. Las consultas para DBeaver están en [consultas-social.sql](consultas-social.sql).

## Fotos y notas de voz

Las fotos se decodifican con ImageIO, se limitan a 16 megapíxeles y 8192 px por lado, se reducen proporcionalmente a 1600 px en su lado mayor y se recodifican a JPEG. Se conserva la proporción, a diferencia del recorte de avatar/banner.

El servidor necesita **ffmpeg y ffprobe en PATH** para la voz; ya están disponibles en este equipo. Verifica una única pista de audio sin vídeo, limita el procesamiento a dos conversiones simultáneas, aplica tiempo máximo y normaliza a AAC mono 24 kHz en MP4. La duración se calcula en el servidor. Los procesos reciben bytes por stdin, con protocolo pipe, sin nombres de archivo ni URLs suministrados por el usuario. No se almacenan archivos temporales en disco.

En el navegador, **Grabar voz** pide permiso, muestra un contador y se detiene a los 60 segundos. Puedes escuchar o descartar la nota antes de pulsar **Enviar nota de voz**. Cambiar de conversación, pestaña o cerrar sesión detiene el micrófono y descarta la grabación pendiente. También hay un selector **Subir audio**.

El micrófono exige HTTPS o un origen local de confianza. En un celular, una URL HTTP con la IP de otro equipo no cumple ese requisito; usa HTTPS para grabar desde el teléfono. La aplicación sigue vinculada a 127.0.0.1 por defecto y no se publica automáticamente en la red. La revisión móvil de este proyecto usa tamaños de navegador; la grabación se probó con MediaRecorder real y un micrófono sintético de Chromium, no con un teléfono físico.

Referencias oficiales: [getUserMedia y contexto seguro](https://developer.mozilla.org/en-US/docs/Web/API/MediaDevices/getUserMedia), [detección de formatos MediaRecorder](https://developer.mozilla.org/en-US/docs/Web/API/MediaRecorder/isTypeSupported_static), [scripts de Postman](https://learning.postman.com/docs/tests-and-scripts/write-scripts/test-scripts/).

## Comprobarlo en PostgreSQL

Después de usar la interfaz o ejecutar las peticiones de Postman, desde la carpeta del proyecto:

```bash
python3 scripts/db.py
```

El script consulta la instancia privada de desarrollo en modo **solo lectura**, sin mostrar la contraseña. Imprime cuentas (sin hashes), contactos, publicaciones, amistades y mensajes con tipo, texto, tamaño del adjunto y duración. Las consultas están en [consultas-social.sql](consultas-social.sql); también puedes ejecutarlas en tu cliente SQL configurado para esa misma base. Una cuenta creada con POST aparece en `usuario`; una solicitud, en `amistad`; texto/fotos/voz, en `mensaje_directo`. Los bytes se almacenan en la columna `adjunto`, no en una carpeta pública.

Pruebas aisladas y evidencia:

```bash
python3 scripts/verify.py
python3 scripts/verify-social.py
# Herramienta opcional de desarrollo; no forma parte del arranque:
npm install --prefix .runtime/postman-tools newman@6.2.3 --no-audit --no-fund
python3 scripts/verify-postman.py
```

Las tres usan PostgreSQL temporal y no borran la base personal. `docs/evidencias/social-postgresql.txt` muestra texto, edición, fotos/voz y tamaño real de BYTEA. `postman-postgresql.txt` muestra los cambios producidos por la colección; `postman-newman.log` registra las 32 peticiones y 64 aserciones.
