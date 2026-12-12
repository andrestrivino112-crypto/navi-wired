# Arquitectura y decisiones

El camino SOAP del sistema externo (`externo/` → `ClienteService`) se describe en [soap-externo.md](soap-externo.md).

```mermaid
flowchart LR
    F[frontend/: React + Vite] --> G[Servidor frontend: proxy /api]
    G --> X[SeguridadFilter: sesión y CSRF]
    X --> C[HttpServlet: HTTP y JSON]
    C --> S[Service: validación y permisos]
    S --> I[Interfaces Repository]
    I --> J[Implementaciones JDBC]
    J --> P[(PostgreSQL)]
    S --> B[ChatBotProvider]
    B --> R[Reglas]
    B --> O[Ollama opcional]
```

Los paquetes de `backend/src/main/java/` `cliente`, `externo`, `benchmark`, `seguridad`, `publicacion`, `social`, `chat` y `perfil` siguen la organización modular observada en joyacrm. `shared` contiene validación, excepciones y traducción JSON reutilizables. `config` solo registra el estado del sistema. La clase de arranque no conoce módulos concretos.

| Capa | Ejemplos | Responsabilidad |
| --- | --- | --- |
| Presentación | `ClienteServlet`, `AuthServlet`, `SeguridadFilter`, `frontend/src/features/contacts/ContactsPage.jsx` | Leer HTTP, identificar la sesión, controlar CSRF y mostrar resultados |
| Negocio | `ClienteService`, `UsuarioService`, `PublicacionService`, `ChatService` | Validación, normalización, autoría y coordinación |
| Persistencia | `ClienteRepository`, `JdbcClienteRepository`, `JdbcChatRepository` | SQL parametrizado, mapeo de filas y transacciones |

Los servlets no contienen SQL. Los repositorios no importan HTTP. Los servicios no reciben request/response. `Sesiones` está en presentación porque manipula HttpSession. `JsonHttp.atender` se ejecuta dentro de cada método del ClienteServlet y dentro del flujo de los demás servlets: no se confía en un ControllerAdvice de MVC.

## SOLID aplicado

- **Responsabilidad única:** `ValidadorCliente` valida; `ClienteService` coordina; el repositorio gestiona JDBC; el servlet decide códigos HTTP.
- **Abierto a extensión:** se elige `ChatBotProvider` en `ChatConfig`; añadir otro proveedor no requiere modificar el servlet ni el frontend.
- **Sustitución:** los proveedores entregan `Respuesta(contenido, proveedor, aviso)`; ambos repositorios cumplen sus contratos de filas/ausencia. No existe implementación de memoria activa.
- **Interfaces específicas:** cada módulo define únicamente las operaciones que consume. `ClienteRepository` cubre el CRUD, `ClienteExternoRepository` la inserción por lotes y `OrigenRepository` el catálogo.
- **Inversión de dependencias:** `ClienteService` recibe `ClienteRepository` y `ChatService` recibe `ChatRepository`/`ChatBotProvider` por constructor. `ClienteService` es una interfaz porque la usan dos entradas: el Servlet y el endpoint SOAP.

## Integridad y concurrencia

El esquema usa `IF NOT EXISTS` y carga el catálogo `origen`; `data.sql` añade datos de demostración, salvo con `NAVI_SEMILLA=ninguna`. Cada operación CRUD de una fila es atómica en PostgreSQL. Nombre, apellido, correo y teléfono se validan en un solo componente, `ValidadorCliente`. `UNIQUE(correo)` resuelve también las carreras de dos peticiones, traduciendo SQLSTATE 23505 a 409. `UPDATE/DELETE ... WHERE id=?` verifican exactamente una fila afectada; se detecta una eliminación concurrente como 404.

La pareja mensaje/respuesta y los datos de memoria explícita del chat se insertan dentro de una transacción con commit/rollback: no queda medio intercambio si falla la segunda inserción. Se prueba un fallo real por longitud para demostrar el rollback. No se mantiene una conexión SQL abierta mientras se espera al bot.

Los DTO están separados en `dto/request` y `dto/response`; los mappers DTO evitan serializar modelos internos directamente. Las lecturas dinámicas de Contactos, Muro y Personas usan MyBatis Starter 4.1.0, con interfaces `@Mapper` y XML en `resources/mappers/`. `<choose>/<when>/<otherwise>` seleccionan ramas fijas para campo, orden y filtros; `#{...}` enlaza valores, sin sustituciones `${...}`. COUNT y LIMIT/OFFSET se ejecutan en PostgreSQL dentro de una transacción de solo lectura REPEATABLE_READ. Las respuestas conservan arrays y publican los metadatos en cabeceras. El directorio sin parámetros devuelve hasta 1 000 clientes por JDBC; React usa consultas paginadas. El muro sin parámetros conserva hasta 50 resultados y las personas sin paginación hasta 12. Chat devuelve los últimos 80 mensajes propios y los mensajes directos conservan su cursor SQL de 50. Contrato completo en [consultas-mybatis.md](consultas-mybatis.md).

Las reacciones del muro viven en `publicacion_reaccion`, con PK `(publicacion_id,usuario_id)`, tipo restringido a like/dislike y FK con `ON DELETE CASCADE`. `PUT /api/publicaciones/{id}/reaccion` reemplaza la reacción propia o la quita con null; DELETE también la quita. La identidad procede de la sesión y se exige CSRF. JDBC usa un upsert dentro de una transacción y un bloqueo `FOR KEY SHARE` sobre la publicación para impedir que un borrado concurrente invalide la FK. La lectura incorpora contadores mediante una agregación lateral y la reacción del lector mediante un JOIN, sin una petición por publicación. El frontend actualiza los contadores a partir de la respuesta confirmada y evita que una lectura anterior sobrescriba el voto recién guardado.

El proyecto es una sola instancia local. Se usan 64 semáforos fijos para evitar peticiones simultáneas por usuario sin mantener mapas que crezcan indefinidamente. Dos usuarios que coincidan en un semáforo pueden recibir un conflicto temporal; no se comparten sus datos. El adaptador Ollama permite una sola generación global.

## Sesiones, permisos y salida de datos

`usuario` está separado de `cliente`. El hash interno nunca se serializa: el DTO `UsuarioVista` excluye la contraseña y el hash. PBKDF2 de Spring Security Crypto aplica sal aleatoria de 16 bytes, 600 000 iteraciones y salida de 256 bits. Véase la [documentación oficial de almacenamiento de contraseñas](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html).

Login y registro renuevan el identificador de HttpSession y el token CSRF. Incluso el login exige primero obtener sesión/CSRF, para evitar login CSRF. El filtro comprueba el token y, cuando existe Origin, que coincida con el origen del servidor. Cookies HttpOnly y SameSite=Strict; `COOKIE_SECURE=true` para HTTPS. Logout invalida la sesión. Las sesiones caducan tras 30 minutos de inactividad y desaparecen al reiniciar, mientras las cuentas y los datos permanecen.

El servidor toma el id del autor y el dueño del historial de la sesión, ignorando ids adicionales del JSON. Las mutaciones del muro incluyen autor en su WHERE y validación del servicio. React representa el contenido como texto y elementos seguros, sin interpolar HTML de usuario ni utilizar dangerouslySetInnerHTML. Se verifica con una etiqueta `img onerror` que permanece como texto. CSP restringe scripts al mismo origen.

No se almacenan tokens, sesiones, contraseñas ni datos de negocio en localStorage. Los mensajes genéricos 500 contienen solo `mensaje`; el detalle técnico queda en logs. El modo académico exige una dirección loopback y solo exime el módulo de clientes.

## Dirección visual

La versión actual **Copland Blue** sigue las tres referencias enviadas por el usuario y las [pantallas de Copland OS](https://lain.wiki/wiki/Copland_OS): fondo azul profundo, reflejos cian, emblema orbital y transiciones holográficas. La navegación por pestañas, las superficies metálicas y la tipografía serif toman como referencia los índices de Encarta. La dirección gris/malva inicial fue sustituida a petición del usuario.

El fondo PNG local fue generado con imagegen a partir de las tres imágenes; los controles no están dibujados en ese fondo: son HTML/CSS/JS accesibles. El símbolo del ojo es un SVG local. Las órbitas solo animan transformaciones; no hay vídeos de fondo, canvas ni WebGL. Las seis secciones usan componentes React con entradas CSS de 300 ms, desactivadas por la preferencia guardada o por reducir movimiento. Las secciones ocupan toda el área disponible; ya no hay controles de arrastre, cierre ni minimización.

El ajuste `animaciones` se persiste en el JSONB de preferencias. El DTO admite los registros anteriores que no incluyen ese campo. Los acentos azul/cian/ámbar conviven con el valor antiguo violeta, representado como azul sin reescribir los registros al arrancar. `prefers-reduced-motion` prevalece sobre la preferencia guardada. Referencias y prompt completo en [diseno-copland.md](diseno-copland.md).

## Memoria e imágenes (17 de noviembre de 2026)

`MemoriaConversacion` extrae solo declaraciones explícitas, omite preguntas y limita los recuerdos a nombre, estudios, intereses y objetivo. `chat_memoria` usa PK `(usuario_id,clave)`. El modelo recibe estos datos junto a un máximo de 16 mensajes recientes; la configuración detallada de Ollama está en el README principal. El borrado de mensajes y recuerdos es una sola transacción y comparte el bloqueo de turno con el envío.

El módulo `perfil` separa transporte binario, validación/recorte con ImageIO y SQL. `PerfilImagenServlet` acepta únicamente escrituras de la sesión actual; la lectura autenticada puede consultar a otro autor. Las imágenes normalizadas se almacenan en `perfil_imagen`, con PK `(usuario_id,tipo)` y versión UUID. `UsuarioVista` devuelve URLs opcionales, nunca bytes, hash ni rutas del disco. El muro obtiene la versión del avatar mediante LEFT JOIN, sin una consulta por publicación.

El ejecutor `local_ai.py` gestiona un proceso de usuario de Ollama y una preparación explícita del modelo. El adaptador Java nunca descarga ni instala modelos; solo consume su API local y conserva una alternativa de reglas identificada. El contrato académico no se modifica.

## Red social y navegación única

`social` conserva Servlet → Service → Repository JDBC. `amistad` impide parejas duplicadas mediante columnas generadas menor/mayor y UNIQUE. Aceptar/rechazar requiere ser destinatario; enviar exige amistad activa. Cada inserción de mensaje bloquea y comprueba la fila de amistad en la misma transacción, evitando enviar si se elimina la amistad mientras se procesa un adjunto. La consulta de historial y archivos permite únicamente a los dos participantes, incluso cuando la amistad deja de estar activa.

`mensaje_directo` almacena texto o BYTEA con restricciones por tipo. Fotos se recodifican a JPEG; voz se valida y normaliza con ffprobe/ffmpeg, protocolo pipe, entradas/salidas acotadas y máximo dos conversiones simultáneas. La normalización termina antes de abrir la transacción de escritura. La respuesta de archivos soporta Range/206; no se exponen rutas públicas de disco.

La interfaz usa una sola navegación: arriba en escritorio, abajo en móvil. Las secciones son páginas completas, sin lanzador ni barra de tareas duplicada. `features/friends/FriendsProvider.jsx` actualiza amistades cada cuatro segundos. `features/chats/hooks/useConversation.js` actualiza la conversación visible cada tres segundos, conserva las claves de mensajes y descarta lecturas tardías después de cambiar de cuenta/conversación. La grabación requiere permiso, se detiene a los 60 s y se escucha antes del envío explícito. Los controles de micrófono se cancelan al cambiar de sección o cerrar sesión.

La colección Postman comprueba cookie/CSRF, GET/POST/PUT y persistencia mediante consultas SQL. La cuenta de prueba no se crea al arrancar; el recorrido la crea únicamente al ejecutarse. Las verificaciones del taller siguen utilizando bases aisladas y conservan los contratos de Cliente.

## Separación de procesos y empaquetado

`frontend/` contiene la aplicación React modular, Vite y el servidor local. Node/npm compilan la salida estática dist/; no hay dependencia de Maven ni acceso directo a PostgreSQL. `backend/` es un proyecto Maven autónomo; el POM raíz solo agrega ese módulo. La compilación produce `backend/target/navi-wired-1.0.0.jar`, sin recursos de interfaz. `spring.web.resources.add-mappings=false` impide servir archivos desde la API. Los servlets conservan sus rutas `/api/*` y sus contratos.

`local.py` inicia Java en 8087, el frontend en 8086 y el sistema externo simulado en 8088. El frontend reenvía `/api/*` al backend local, preservando Host/Origin, cookies HttpOnly/SameSite, token CSRF, Content-Type y Range/206. El navegador mantiene un único origen y no necesita CORS. El proxy rechaza hosts externos, cuerpos ambiguos o de más de 8 MiB y no publica su propio código ni listados. Los archivos compilados conservan CSP y `nosniff`; Vite reconstruye la interfaz por separado y nunca requiere reconstruir el JAR. Si el backend se detiene, el frontend sigue sirviendo la interfaz y responde 502 a la API; recupera la conexión tras su reinicio.

Este servidor frontal es de desarrollo, HTTP y loopback. Para distribuir la aplicación hace falta configurar HTTPS y un proxy de confianza; no se habilita acceso de red automáticamente. Postman puede llamar directamente al backend, sin pasar por la interfaz. `verify-separation.py` y la revisión de navegador comprueban los dos procesos con una base temporal.

## Directorio y React

La búsqueda social admite un texto vacío para listar hasta doce cuentas reales distintas de la sesión. Con texto se usa `strpos(alias,?)>0`, con parámetros JDBC y mínimo dos caracteres. Esto elimina la necesidad de conocer un prefijo exacto antes de ver a alguien. La aceptación, estados y permisos del backend se conservan. La semilla añade cuentas `demo_*` que no permiten iniciar sesión.

La UI se organiza en app, features y shared. SessionProvider deduplica el GET anónimo para evitar cookies/CSRF distintos en el doble montaje de StrictMode. FriendsProvider comparte listas y contadores; cada conversación tiene su propio hook y editor. Los abortos afectan a lecturas y los resultados tardíos se descartan al desmontar. Las escrituras siguen siendo autorizadas y persistidas por el backend.
