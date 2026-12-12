# Benchmark de usuarios: API REST y Servlet

## Qué hace el benchmark

El benchmark es una prueba que **mide y compara cuánto tarda la aplicación en responder a una consulta de usuarios** mediante dos rutas: una implementada con Spring REST y otra con Servlet manual. Ambas consultan los mismos datos de PostgreSQL y devuelven el mismo formato de respuesta para que la comparación sea equivalente.

Al iniciarlo, realiza varias consultas GET de calentamiento y después repite las consultas para recoger tiempos reales en milisegundos. Comprueba que las dos rutas devuelvan los mismos usuarios y calcula mediana, promedio, percentil 95, mínimo y máximo.

En la parte superior muestra **cuál tuvo la menor mediana**, la diferencia en tiempo y porcentaje, y una explicación breve de los posibles motivos. También permite descargar las muestras en JSON. Solo consulta datos: no crea, modifica ni elimina usuarios.

Su objetivo es observar el rendimiento de ambas implementaciones en esa ejecución. El tiempo incluye el recorrido desde el navegador hasta PostgreSQL y la recepción y conversión del JSON; por eso también influyen la red y la carga del equipo. No determina que una implementación sea siempre más rápida.

## Cómo usarlo

1. Inicia NAVI desde la raíz del proyecto:

   ```bash
   python3 scripts/local.py --open
   ```

2. Inicia sesión y abre **Amigos → Benchmark de usuarios**. También puedes ir directamente a [Benchmark](http://127.0.0.1:8086/#/benchmark).
3. Elige **muestras por implementación** y **usuarios por respuesta**. El filtro de alias es opcional; acepta al menos dos caracteres.
4. Pulsa **Iniciar benchmark** y mantén la pestaña visible hasta terminar.
5. Compara las métricas o pulsa **Descargar JSON** para conservar todas las muestras.

El módulo consulta usuarios reales de PostgreSQL y no crea ni modifica cuentas. Excluye tu propia cuenta, igual que Amigos. Si la lista sale vacía, elimina el filtro o registra otra cuenta. El tamaño seleccionado es un máximo: pedir 100 usuarios no genera usuarios si solo existen 5.

## Qué se compara

| Implementación | Ruta GET | Manejo HTTP |
| --- | --- | --- |
| API REST con Spring MVC | `/api/benchmark/usuarios/rest` | `@RestController`, `@GetMapping` y conversión automática a JSON |
| Servlet manual | `/api/benchmark/usuarios/servlet` | `HttpServlet` a través de `JsonServlet`, `doGet` y escritura explícita del JSON |

Ambas rutas requieren la misma sesión y usan **el mismo servicio, DTO de respuesta, mapper MyBatis y PostgreSQL**. Cada petición ejecuta `COUNT` y `SELECT` paginado, con la transacción de lectura existente de `ConsultaPersonasService`. No se comparan datos en memoria contra datos en SQL.

Spring MVC también se basa en Servlet. El nombre «REST vs Servlet» describe aquí la comparación entre **un controlador Spring MVC y el manejo manual de HTTP**, no entre dos tecnologías independientes. Las APIs originales del proyecto se conservan.

Los únicos campos de usuario devueltos son `id`, `alias`, `descripcion` y `avatarUrl`; no se devuelven correos ni contraseñas.

## Cómo se mide

- Método **GET**, primera página y orden por ID ascendente; mismo filtro y tamaño en ambas rutas.
- **Una petición a la vez**. Se sortea qué implementación empieza y se alterna el orden en cada pareja.
- Se hacen **10 peticiones de calentamiento por ruta**, excluidas de las estadísticas.
- Después se toman **10, 30, 50 o 100 muestras por ruta**, según la selección.
- Se usa `performance.now()` desde antes de enviar la petición hasta recibir y convertir el JSON. Se comprueba que los datos coincidan durante toda la ejecución.
- Si cambia la lista de usuarios, una ruta falla o la respuesta no cumple el contrato, se descarta el resultado. Puedes cancelar; salir del apartado o cambiar a otra pestaña también interrumpe la medición.

Con 30 muestras se envían **80 peticiones**: 60 medidas y 20 de calentamiento. El límite de cada petición es 15 segundos y el de toda la prueba, 3 minutos. El progreso avanza por parejas completadas.

El tiempo incluye **navegador → proxy frontend → backend → PostgreSQL → respuesta JSON**, junto con red, autenticación, procesamiento y conversión del cuerpo. No es una medición aislada del controlador ni una prueba de carga con usuarios simultáneos. El calentamiento ayuda con conexiones y cachés; no garantiza que la JVM haya alcanzado un rendimiento estable.

## Cómo leer los resultados

Al terminar aparece un resumen en la parte superior con la implementación de **menor mediana**, la diferencia en ms y el porcentaje de tiempo ahorrado respecto a la mediana más lenta: `(lenta − rápida) / lenta × 100`. Si ambas medianas coinciden al redondear a dos decimales, se muestra un empate a esa precisión. La explicación indica posibles motivos, sin presentar la latencia total como prueba de una causa interna concreta.

| Métrica | Significado |
| --- | --- |
| Mediana | Valor central de las muestras ordenadas. Si hay un número par, promedio de los dos centrales. |
| Promedio | Suma de los tiempos dividida entre la cantidad de muestras. |
| Percentil 95 (p95) | Muestra en la posición `ceil(0.95 × N)` de la lista ordenada. El 95 % de las respuestas no supera ese tiempo. |
| Mínimo / máximo | Respuesta más rápida y más lenta observadas. |

Todos los tiempos se expresan en **milisegundos (ms)**. Las barras comparan medianas en una escala común. Un tiempo menor indica mayor rapidez **en esa ejecución**; diferencias pequeñas pueden deberse al ruido de la medición.

Repite la prueba varias veces con el mismo filtro, tamaño y cantidad de muestras. Evita registrar o editar perfiles durante la medición. Si accedes mediante Cloudflare, los tiempos incluyen el túnel y la conexión: no mezcles esas cifras con las obtenidas en localhost. El sondeo normal de chats y el resto de la carga del equipo pueden influir.

## API y estructura

Ejemplo de consulta para cada ruta, usando una sesión autenticada:

```http
GET /api/benchmark/usuarios/rest?pagina=1&tamano=20&buscar=&orden=id&direccion=asc
GET /api/benchmark/usuarios/servlet?pagina=1&tamano=20&buscar=&orden=id&direccion=asc
Accept: application/json
```

Respuesta `200`, con este formato (ejemplo ilustrativo de una lista vacía):

```json
{"elementos":[],"total":0,"pagina":1,"tamano":20}
```

Parámetros: `pagina` desde 1; `tamano` de 1 a 100; `buscar` por alias; `orden=id|alias`; `direccion=asc|desc`. La interfaz fija página 1 y orden ID ascendente para mantener condiciones equivalentes. Sin sesión se devuelve `401`; parámetros inválidos, `400`. Las respuestas llevan `Cache-Control: no-store`. El SQL enlaza valores con `#{...}` y permite solo columnas y direcciones conocidas.

```text
frontend/src/features/benchmark/
  BenchmarkPage.jsx          Interfaz, cancelación, métricas y descarga
  api.js                     Medición HTTP, comparación de datos y estadísticas
  benchmark.css              Estética Copland y adaptación a móvil
backend/src/main/java/ec/edu/naviwired/benchmark/
  config/                    Registro de la ruta Servlet
  controller/                Adaptadores REST y Servlet
  dto/request/               Parámetros de entrada
  dto/response/              Colección de usuarios con metadatos
  service/                   Consulta compartida, reutiliza el módulo social
backend/src/main/resources/mappers/social/PersonaConsultaMapper.xml
                             SQL compartido: filtros, COUNT y LIMIT/OFFSET
```

El JSON descargado contiene fecha, origen, navegador, parámetros, rutas, calentamiento, métricas, muestras individuales y usuarios consultados. No incluye cookies ni tokens. La interfaz conserva el resultado mientras permanezcas en el apartado; descarga el archivo si quieres guardarlo.

## Verificación reproducible

```bash
./mvnw -q -DskipTests package
python3 frontend/build.py
python3 scripts/verify-benchmark.py
python3 scripts/visual.py --benchmark-only
```

La prueba visual requiere Playwright disponible para Node y Chromium (`CHROMIUM_PATH` permite elegir su ejecutable). Si Playwright está instalado fuera del proyecto, indica su ruta mediante `PLAYWRIGHT_MODULE`. Ambas pruebas crean PostgreSQL temporal, con usuarios de prueba explícitos, y lo eliminan al finalizar; no usan la base personal.

Evidencias en `docs/evidencias/`: `benchmark-api-results.json`, `benchmark-browser-results.json`, `benchmark-browser-measurements.json` y capturas `benchmark-*.png`. El archivo de mediciones contiene tiempos reales de Chromium en el entorno temporal; son referencia de esa ejecución, no valores garantizados.

Referencias: [Spring Web MVC y la API Servlet](https://docs.spring.io/spring-framework/reference/web/webmvc.html), [medición con performance.now()](https://developer.mozilla.org/en-US/docs/Web/API/Performance/now).
