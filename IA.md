# Declaración de uso de inteligencia artificial

NAVI WIRED es un proyecto académico de Lenguajes II. Este documento declara qué herramientas de IA se usaron, qué hicieron y cómo se comprobó su trabajo. Solo afirma lo que el repositorio permite verificar.

## Herramientas

| Herramienta | Para qué se usó |
| --- | --- |
| Claude Code (Anthropic), modelo Claude Sonnet 5.5 | Asistente de programación en el entorno del estudiante. Hizo el trabajo descrito abajo (11 de diciembre de 2026). |
| Herramienta de generación de imágenes | Fondo `frontend/public/assets/images/wired-blue.png`, según `docs/diseno-copland.md` («Arte de fondo»), que conserva el prompt. |
| Consulta de documentación técnica (Context7) | Búsquedas de documentación de Spring Boot. No se envió código ni datos del proyecto. |

## Ampliación SOAP y carga masiva: qué hizo la IA

El trabajo del 11 de diciembre de 2026 se hizo en rondas, a petición del estudiante. El plan y el diseño de cada una están en `docs/superpowers/`.

1. **SOAP y carga masiva.** El estudiante pidió un servicio SOAP para un sistema externo simulado, capaz de recibir 200 000 registros sin colapsar, sin modificar lo que ya estaba hecho. La IA propuso un diseño, el estudiante lo aprobó antes de escribir código y la IA lo implementó con desarrollo guiado por pruebas, en tablas propias.
2. **Tres capas y SOLID.** El estudiante pidió reorganizarlo. La IA auditó su módulo, separó filtros, servicio, validación y repositorios y añadió una prueba que lee los `import`.
3. **Cumplir la rúbrica.** El estudiante autorizó modificar el código existente. El sistema externo pasó a registrar en la misma tabla `cliente` que usa el CRUD, a través del mismo `ClienteService`; desaparecieron las tablas propias de la primera ronda.
4. **Publicación.** El estudiante pidió subir el trabajo al repositorio. La IA adaptó los scripts de verificación que aún usaban el esquema anterior, actualizó la documentación e hizo el commit y el push.

**Código existente modificado en la ronda 3:**

- `schema.sql`: tabla `origen`, columnas `origen_id`, `codigo_externo` y `creado_en` en `cliente`, restricciones CHECK y migración que conserva las filas;
- el módulo `cliente`: `ClienteService` pasa a interfaz con validación Bean Validation y registro por lotes; las respuestas incluyen el origen;
- errores JSON con un mensaje por campo y formularios de React que los muestran y deshabilitan **Guardar**;
- filtro y columna de origen en Contactos;
- `SeguridadFilter`, para admitir el SOAP externo sin sesión (usa su propia clave);
- `scripts/local.py` y `support.py`, para arrancar el simulador como aplicación aparte.

**Pendiente de la rúbrica:** diagrama entidad-relación en `docs/`, colección de Insomnia o SoapUI con las llamadas SOAP y documento de preguntas de defensa.

## Cómo se verificó (ejecuciones del 11 de diciembre de 2026)

- `python3 scripts/verify.py`: 150 pruebas JUnit y 101 comprobaciones HTTP.
- `verify-queries.py`, `verify-benchmark.py`, `verify-social.py` y `verify-reactions.py`: aprobados.
- `python3 scripts/test-externo.py --arranque`: 40 pruebas y arranque del JAR con la semilla.
- `node --test simulador/test/soap.test.mjs` (11 pruebas) y `python3 -m unittest discover -s simulador/test` (9 pruebas).
- `python3 scripts/verify-soap-masivo.py`: 200 000 registros por SOAP contra el JAR real con heap de 384 MB. Terminó en 7,0 s, el reenvío insertó 0, la API respondió siempre (máximo 67 ms) y con 12 lotes simultáneos hubo 10 respuestas 503 y 2 aceptadas.
- Pruebas en Chromium de Contactos (origen, errores por campo, **Guardar**) y del simulador (registro, consulta y SOAP Fault). Los scripts están en `scripts/`.

## Uso de IA dentro del producto

El chat tiene un proveedor de reglas y, opcionalmente, un modelo local de Ollama (`docs/arquitectura.md`). El servicio SOAP externo no usa IA.

## Trabajo anterior a esta ampliación

El historial de Git tiene dos commits del 3 de diciembre de 2026 y no indica con qué herramienta se escribió cada archivo anterior. Lo que el repositorio declara expresamente es el fondo generado con IA. `docs/requisitos-taller.md` está redactado como informe de un asistente.

## Límites y responsabilidad

- La IA puede equivocarse. Todo se contrastó con pruebas, pero la persona que entrega el trabajo es responsable de revisarlo, ejecutarlo y poder explicarlo.
- Los 200 000 registros son sintéticos (`EXT-000001`…, correos `@externo.test`). No hay datos personales reales.
- No hay credenciales reales en el repositorio: la clave del sistema externo se toma de `NAVI_SOAP_KEY` o se genera al arrancar. Las claves que aparecen en guías y pruebas (`clave-de-revision` y similares) son valores de ejemplo para una instancia local, y las cuentas `demo_*` no permiten iniciar sesión.
- Límite conocido: el servicio reparte dos permisos de ingesta antes de leer el cuerpo. Un cliente con clave válida que anuncie un cuerpo grande y no lo envíe retiene un permiso hasta que venza la conexión.
