# Frontend NAVI WIRED · React

La interfaz usa **React 19.3.1 + React DOM 19.3.1**, compilada con **Vite 8.3.8** y el plugin React 6.3.0. No usa Angular. El backend permanece separado en `../backend/` y no contiene recursos de interfaz. Node.js >=22.12 y npm son necesarios para compilar; no se necesita Maven ni acceso a PostgreSQL desde el frontend.

## Ejecutar

Desde la raíz del proyecto, el comando habitual coordina interfaz, API y base:

```bash
python3 scripts/local.py --open
```

Para trabajar por separado:

```bash
# Terminal 1: API y base, puerto 8087
python3 scripts/local.py --backend-only
# Terminal 2: Vite con recarga automática, puerto 5173
npm --prefix frontend ci
npm --prefix frontend run dev
```

Vite reenvía `/api/*` al 8087. Para otro origen local de API exporta `NAVI_API_URL` antes de ejecutar Vite. Conserva Host y Origin para las comprobaciones CSRF.

Para la versión compilada, puerto 8086:

```bash
python3 frontend/server.py --port 8086 --backend http://127.0.0.1:8087
```

`server.py` llama a `build.py`, que prepara las dependencias si faltan y compila cuando cambian las fuentes. Puedes ejecutar `python3 frontend/build.py` por separado y recargar sin reiniciar Java. `npm --prefix frontend run build` también genera `dist/`. El lockfile fija las versiones; `node_modules/` y `dist/` son archivos generados ignorados en Git.

## Carpetas modulares

```text
src/app/                       Composición de la aplicación y sesión
  App.jsx                      Una navegación, seis secciones, rutas hash
  providers/SessionProvider.jsx Cookie, CSRF, login y logout
src/features/
  auth/                        Acceso/registro y LogoutButton con reintento
  friends/                     Directorio, solicitudes y FriendsProvider
  chats/                       Lista de chats, conversación, mensajes y editor
    hooks/useConversation.js   Historial, lectura, paginación y actualización
    hooks/useVoiceRecorder.js  Permiso, grabación, límite y limpieza del micrófono
  contacts/                    CRUD académico Cliente y diálogos
  feed/                        Muro, edición y PostReactions con likes/dislikes
  echo/                        Asistente, memoria y formato seguro
  settings/                    Perfil, imágenes y preferencias
src/shared/
  api/client.js                Fetch con cookies, CSRF y errores
  components/                  Icon, Avatar, Modal, WindowTitle, WiredBackdrop y MessageContent
  utils/                       Formato de fechas
src/styles/                    Tokens, layout y estilos comunes
public/assets/                 Fondo Copland y símbolos locales
dist/                          Salida compilada servida por Python
```

Cada módulo tiene su archivo API. La sesión se mantiene en contexto; el navegador no guarda tokens ni datos de negocio en localStorage. React escapa los mensajes: no se usa `dangerouslySetInnerHTML`. Los efectos limpian intervalos, peticiones y micrófono al salir. Las actualizaciones del chat conservan claves de mensajes para no reconstruir los reproductores de audio.

## Flujo de usuario

**Amigos** muestra cuentas disponibles sin buscar primero. Se puede buscar una parte del alias, enviar una solicitud, aceptar/rechazar las recibidas y cancelar las enviadas. La interfaz muestra el estado real y permite reintentar un fallo. **Chats** contiene las amistades aceptadas y abre su conversación; en móvil la flecha vuelve a la lista. Fotos y voz tienen vista previa y envío explícito. Echo permanece independiente.

La navegación usa `#/chats`, `#/chats/{amistadId}`, `#/amigos`, `#/muro`, `#/echo`, `#/contactos` y `#/ajustes`; permite recargar un chat y usar Atrás/Adelante sin configurar rutas de servidor. Hay una sola barra, arriba en escritorio y abajo en móvil.

Contactos, Muro y el directorio de personas consultan filtros, orden y paginación en SQL a través de la API MyBatis. `shared/hooks/usePagedCollection.js` centraliza metadatos HTTP, peticiones cancelables, páginas y tamaños; `useDebouncedValue.js` limita consultas al escribir y `shared/components/Pagination.jsx` mantiene los controles Anterior/Siguiente. El resultado de un filtro se cuenta en PostgreSQL y no se calcula sobre una página ya recortada. El frontend sigue siendo React y no incorpora JSTL. Parámetros y cabeceras en [consultas-mybatis.md](../docs/consultas-mybatis.md).

La barra de título de todas las secciones incluye **Cerrar sesión**, visible en escritorio y celular con un área táctil de 44 px. Conserva también el control de Ajustes. `styles/copland.css` mantiene el acabado retro; `styles/wired-motion.css` aplica aperturas con interpolación continua, barridos, órbitas, entradas de paneles y reflejos Y2K. Se usan curvas `cubic-bezier` para las entradas y movimiento lineal para órbitas/barridos, sin secuencias `steps()`. El ajuste **Animaciones futuristas de los 2000** detiene todos los efectos al desactivarse; se respeta `prefers-reduced-motion`. `WiredBackdrop` es decorativo y no intercepta entradas ni ocupa espacio de lectura.

El muro incluye `PostReactions.jsx`: botones **Me gusta** / **No me gusta** con `aria-pressed`, contadores y error recuperable. Un PUT a `/api/publicaciones/{id}/reaccion` guarda la selección y devuelve la publicación actualizada. Pulsar la reacción seleccionada envía `tipo: null`; la otra cambia el voto. Se bloquean ambos botones durante la petición para evitar envíos repetidos. La API devuelve `likes`, `dislikes` y `miReaccion` según la sesión; no se guardan votos en localStorage.

El servidor compilado escucha en loopback y aplica CSP, cookies/CSRF y proxy privado de archivos con Range/206. Si la API cae, la interfaz sigue disponible y las llamadas devuelven 502. Para grabar desde un teléfono se necesita HTTPS y permiso del micrófono; el arranque local no publica la app en la red.

Para compartir por HTTPS, `python3 scripts/share.py` inicia un Quick Tunnel de Cloudflare y otra instancia de este servidor en 8089. El modo `--public-origin https://…trycloudflare.com` permite únicamente ese origen externo; después de validarlo traduce Origin al Host del salto HTTP local para conservar la comprobación CSRF de Java. Añade `Secure` a las cookies existentes. Cloudflared debe enviar `--http-host-header 127.0.0.1:8089`; los encabezados de reenvío suministrados por clientes se descartan. El proceso local 8086 conserva su comportamiento.

## Verificación

Desde la raíz, con Chromium y Playwright preparados según el README principal:

```bash
python3 scripts/verify-separation.py
python3 scripts/visual.py
python3 scripts/visual.py --motion-only
python3 scripts/visual.py --queries-only
```

Las pruebas utilizan PostgreSQL desechable. `react-browser-check.cjs` recorre dos cuentas reales, solicitudes, Chats, fotos, MediaRecorder, CRUD, muro, perfil y diez tamaños de pantalla. No se presentan como una prueba en un teléfono físico. Consulta [API y Postman](../docs/api-social.md) y [arquitectura](../docs/arquitectura.md).
