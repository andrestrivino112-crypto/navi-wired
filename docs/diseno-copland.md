# NAVI WIRED · Copland Blue

La dirección visual se actualizó a partir de las tres imágenes del usuario: la pantalla orbital azul, el arranque Aurora y el equipo iluminado en azul. La segunda se trata como referencia de una reinterpretación, no como un sistema oficial de Microsoft.

Se consultaron [Copland OS y sus transiciones holográficas](https://lain.wiki/wiki/Copland_OS), [capturas de Encarta 97](https://winworldpc.com/product/encarta/1997) y la [presentación original de Encarta 97 de Microsoft](https://news.microsoft.com/source/1996/09/09/encarta-puts-the-world-at-your-fingertips/).

La interfaz combina fondo azul profundo, reflejos cian, marcos metálicos con biseles, tipografía serif de enciclopedia y etiquetas monoespaciadas. El emblema SVG del ojo y sus órbitas se interpretan a partir de las referencias. El fondo es una imagen local estática; los controles, el texto y las animaciones son HTML/CSS/JS reales, no una captura colocada sobre la aplicación.

Las seis secciones actuales son Chats, Amigos, Muro, Echo, Contactos y Ajustes. Usan entradas distintas y una sola barra de navegación: superior en escritorio e inferior en móvil. El marco retro conserva biseles y barras de título; el contenido sigue organizado en módulos React. La navegación admite flechas, Home y End. No se añaden controles de ventana sin función.

El ajuste «Animaciones futuristas de los 2000» se guarda en PostgreSQL. Al desactivarlo se cancelan todas las animaciones, transiciones y movimientos de fondo, incluidos los del acceso. `prefers-reduced-motion` tiene prioridad. Se usan barridos y aperturas con interpolación continua en marcos, pestañas, paneles, mensajes y botones, con órbitas y rejilla de fondo. La revisión de fluidez sustituye los pasos discretos por curvas de aceleración o movimiento lineal y desplaza la rejilla con `transform`. El texto permanece quieto después de la entrada. No se añaden destellos a pantalla completa, vídeos ni WebGL. Las preferencias antiguas siguen siendo válidas: violeta se representa con el nuevo azul, y las cuentas sin el campo animaciones reciben el valor predeterminado sin alterar sus registros al arrancar.

## Restauración visual del 18 de noviembre de 2026

Se tomó como referencia la interfaz Copland previa a la migración a React: el mismo fondo azul orbital, degradados metálicos, botones biselados, ventanas rectas, tipografía serif y acentos cian. `frontend/src/styles/copland.css` aplica ese acabado sobre los componentes existentes y `shared/components/WindowTitle.jsx` dibuja la barra de cada sección. Se conservan las funciones de Amigos y Chats, rutas, formularios, imágenes, voz, perfil, preferencias y separación frontend/backend. El ajuste es de presentación; no requiere migraciones de base de datos ni reiniciar Java.

La barra de cada sección mantiene el botón **Cerrar sesión** a la vista y con un área táctil de 44 px. `features/auth/LogoutButton.jsx` usa la sesión existente; `styles/wired-motion.css` y `shared/components/WiredBackdrop.jsx` separan los efectos Y2K de la lógica de los módulos. Las animaciones son CSS y no remontan el historial, el editor ni los reproductores durante las actualizaciones del chat.

## Arte de fondo

- Archivo del proyecto: `frontend/public/assets/images/wired-blue.png`.
- Emblema vectorial: `frontend/public/assets/icons/copland-eye.svg`.
- Método: herramienta integrada `image_gen`, usando las tres imágenes del usuario como referencias; sin CLI ni claves API.
- La imagen generada se examinó antes de incorporarla y se conserva también en su ubicación original de generación.

Prompt final utilizado:

```text
Use case: stylized-concept. Asset type: background wallpaper for a working retro web desktop called NAVI WIRED. Input images 1, 2, 3 are visual references supplied by the user: the original blue Copland OS screen from Serial Experiments Lain, an Aurora fan boot screen, and a dark neon blue physical computer setup. Create a polished atmospheric wallpaper inspired by those references, NOT a UI screenshot or mockup. Landscape 16:10. Deep midnight navy and saturated cobalt, luminous electric cyan, late-1990s pre-rendered 3D CD-ROM/Encarta visual quality, smooth airbrushed radial light, an ethereal large central lens/eye-like circular ripple and delicate orbital arcs. Large softly blurred concentric circular forms, a few small glasslike luminous satellites, subtle projected vertical light shafts and faint analog texture. Keep the center and left-center spacious for crisp SVG overlays, keep the right half dark and quiet behind forms. No text, no letters, no UI controls, no logos, no physical monitor or keyboard, no characters, no watermark. Restrained cyan glow rather than overwhelming bloom. This is a lightweight static artistic backdrop; interactive eye symbol and orbital animation will be built separately in code.
```
