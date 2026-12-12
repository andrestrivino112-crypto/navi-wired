# Servicio SOAP externo con carga masiva de 200 000 registros

> **Nota de la segunda ronda (11 de diciembre de 2026).** Este diseño describe la primera entrega del módulo. Después se reestructuró en tres capas con SOLID: el servicio pasó a interfaz más implementación, el repositorio se dividió en dos, el filtro en tres y la validación en una regla por campo. La estructura vigente está en `docs/soap-externo.md`; los nombres de clases de este documento y del plan son los de la primera entrega.

Estado: aprobado por el usuario el 11 de diciembre de 2026 (conversación). Las decisiones marcadas como *decisión propia* las tomó quien diseña y el usuario las aceptó al aprobar el conjunto.

## Intención

NAVI WIRED recibe datos de un sistema externo simulado mediante SOAP. La prueba de aceptación es que el sistema **absorba 200 000 registros sin colapsar**: sin agotar memoria ni conexiones, sin dejar de atender la API REST/Servlet existente y sin duplicar datos si el externo reintenta.

Además, el repositorio incluye `IA.md` con la declaración de uso de IA.

## Objetivos

- WSDL publicado por NAVI con dos operaciones: `Consultar` y `Registrar`.
- Una pantalla aparte, sin relación con el escritorio de NAVI, que simula el sistema externo y consume ese WSDL.
- Carga de 200 000 registros en lotes, con progreso, reintentos y verificación final.
- Esquema PostgreSQL nuevo con PK, FK, UNIQUE, CHECK y semilla.
- Validación en tres capas para los registros externos: pantalla externa, servicio Java y CHECK en PostgreSQL.
- `IA.md` en la raíz.

## No objetivos y antiobjetivos

- **No se modifica nada de lo ya entregado**: ni `cliente`, ni el CRUD, ni `ErrorResponse`, ni el SOAP de cédula, ni React, ni el README, ni los scripts existentes. La única edición a código existente es un cambio aditivo de pocas líneas en `SeguridadFilter` (ver Restricciones).
- No se guardan los 200 000 registros en la tabla `cliente`. Un fallo de este tipo es un antiobjetivo: `GET /api/clientes` sin parámetros devuelve toda la tabla, y 200 000 filas lo hundirían.
- No hay cola asíncrona ni proceso en segundo plano: cada lote se confirma antes de responder.
- No hay autenticación WS-Security completa. La clave por cabecera basta para un sistema simulado en loopback.

## Restricciones halladas en el proyecto

- El proxy del frontend (`frontend/server.py`) rechaza cuerpos de más de 8 MiB. Un único mensaje con 200 000 registros pesaría unos 40 MB. Por eso la carga es por lotes.
- `SeguridadFilter` responde 404 a toda ruta `/api/soap/*` salvo la de cédula, y exige sesión y CSRF a los POST. El sistema externo no tiene sesión.
- El pool de Hikari tiene 6 conexiones (`application.properties`). Los lotes simultáneos deben dejar conexiones libres para el resto de la API.
- Spring Web Services ya está en el POM (`spring-boot-starter-webservices`) y todo archivo `*.wsdl` de `classpath:/wsdl/` se publica en `/api/soap/<nombre>.wsdl`. La ruta `/api/soap/*` ya está registrada.
- `schema.sql` se ejecuta al arrancar (`spring.sql.init.mode=always`). El esquema nuevo debe cargarse sin editarlo.
- `scripts/verify.py` exige `cliente` vacío en su caso 1. La semilla nueva no puede tocar `cliente`.
- Las dependencias de React no deben cambiar: la pantalla externa vive en `frontend/public/`, que Vite copia tal cual a `dist/` y que `build.py` ya incluye en su huella.
- `frontend/server.py` solo sirve `/`, `/index.html` y `/assets/*`; cualquier otra ruta estática da 404. Para no editarlo, la pantalla externa se publica bajo `/assets/externo/`.

## Enfoques considerados

1. **Un solo mensaje SOAP con los 200 000 registros.** Descartado: supera el límite de 8 MiB del proxy, obliga a leer decenas de MB en memoria por petición y un fallo al final pierde todo.
2. **Lotes de 2 000 registros por llamada SOAP, con carga acotada (elegido).** Memoria acotada por petición, cada lote es una transacción, el externo puede reintentar sin duplicar y la pantalla muestra progreso real.
3. **`Registrar` asíncrono con ticket y consulta de estado.** Descartado: añade tablas de trabajos, un hilo de fondo y estados intermedios que el requisito no pide.

## Diseño

### Contrato SOAP

Archivo `backend/src/main/resources/wsdl/externo.wsdl`, espacio de nombres `urn:naviwired:externo`, estilo document/literal como el WSDL de cédula. Publicado en `GET /api/soap/externo.wsdl`; el servicio responde en `POST /api/soap/externo`.

`Consultar`
- Entrada: `sistema` (código), y opcionalmente `codigoExterno` o `correo`.
- Salida: `total` (registros recibidos de ese sistema) y hasta 20 `registro` que coincidan con el criterio.

`Registrar`
- Entrada: `sistema` y de 1 a 2 000 `registro`, cada uno con `codigoExterno`, `nombre`, `apellido`, `correo` y `telefono` opcional.
- Salida: `recibidos`, `insertados`, `duplicados`, `rechazados` y hasta 20 `rechazo` con `posicion`, `codigoExterno` y `motivo`.
- Un registro inválido se rechaza sin tumbar el lote. Un registro cuyo `(sistema, codigoExterno)` ya existe, o está repetido dentro del lote, cuenta como duplicado.

Errores del mensaje completo (clave ausente o incorrecta, sistema desconocido o inactivo, lote vacío o de más de 2 000, XML mal formado) se devuelven como SOAP Fault. Cliente: faultcode `Client`. Servicio saturado: `Server` con código de detalle `OCUPADO`.

### Entrada y protección (filtro propio, orden posterior a `SeguridadFilter`)

Una clase nueva en el módulo nuevo, registrada solo para `/api/soap/externo`, hace en este orden y antes de que Spring WS lea el cuerpo:
1. Compara la cabecera `X-Api-Key` con `NAVI_SOAP_KEY` en tiempo constante. *Decisión propia:* si la variable no existe, se genera una clave aleatoria al arrancar y se escribe una vez en el log. Respuesta 401 en formato Fault si no coincide.
2. Exige `Content-Length` conocido y de como máximo 2 MiB. Si no, 413.
3. Intenta tomar un permiso de un semáforo de 2. Sin permiso responde 503 con `Retry-After: 1` y un Fault `OCUPADO`, sin leer el cuerpo.

Así el límite de memoria y de conexiones se cumple por construcción: como mucho 2 lotes de unos 0,5 MB en proceso y 2 de las 6 conexiones en uso.

### Cambio en código existente

En `SeguridadFilter`, después de fijar cabeceras y `Cache-Control`, una rama que deje pasar sin sesión ni CSRF `POST /api/soap/externo` y `GET /api/soap/externo.wsdl` (`chain.doFilter` y retorno). La autenticación de esa ruta la hace el filtro propio. El resto del filtro no cambia.

### Capas

Módulo nuevo `ec.edu.naviwired.externo`, con la misma separación que el resto del proyecto:
- `soap/ExternoEndpoint`: lee el payload, arma la respuesta, sin SQL.
- `service/ExternoService`: valida cada registro con `shared.exception.Validacion` y las mismas reglas que los CHECK, y orquesta el lote.
- `repository/ExternoRepository` e implementación JDBC: una sola sentencia por lote.
- `dto/request` y `dto/response` para los datos de entrada y salida.
- `config/ExternoConfig`: registro del filtro y del semáforo.

Inserción por lote, en una transacción: `INSERT … SELECT … FROM unnest(?::text[], …) ON CONFLICT (sistema_id, codigo_externo) DO NOTHING`, con las filas afectadas como `insertados`. No se usan inserciones fila a fila.

### Base de datos

Archivos nuevos `schema-all.sql` y `data-all.sql` en `backend/src/main/resources/` (Spring Boot los carga con la plataforma por defecto `all`, después de `schema.sql`). Si no se cargaran, el plan los sustituye por una clase `ExternoEsquema` con la misma idempotencia; no se edita `schema.sql`.

`sistema_externo`: `id` PK, `codigo` UNIQUE con CHECK de formato, `nombre` con CHECK de no vacío, `activo`.

`registro_externo`: `id` PK; `sistema_id` FK a `sistema_externo`; `codigo_externo`; `nombre`; `apellido`; `correo` con CHECK de formato y minúsculas; `telefono` con el mismo formato permitido que `cliente`; `recibido_en`; UNIQUE `(sistema_id, codigo_externo)`; índice `(sistema_id, correo)` para `Consultar`.

Semilla idempotente (`ON CONFLICT DO NOTHING`): dos sistemas externos simulados. No se siembran registros: los 200 000 los genera la pantalla.

### Pantalla del sistema externo

Archivos estáticos en `frontend/public/assets/externo/` (`index.html`, `externo.js`, `soap.js`, `externo.css`), servidos en `/assets/externo/index.html`. *Decisión propia:* esa ruta, menos corta que `/externo/`, evita editar `server.py`. Sin React, sin login de NAVI, con aspecto propio que deje claro que es «otro sistema». Hace el trabajo de un cliente SOAP real:
- Carga y muestra el WSDL desde `/api/soap/externo.wsdl`, y construye los sobres a partir de sus operaciones.
- Campo de clave (solo en memoria, nunca en `localStorage`) y selector de sistema.
- Formulario de `Consultar` y formulario de `Registrar` de un registro, ambos con validación reactiva campo a campo (misma regla que el servicio y los CHECK) y mensajes accesibles.
- Panel de carga masiva: genera de forma determinista 200 000 registros sintéticos (`EXT-000001`…, correos `@externo.test`), los envía en 100 lotes de 2 000 con 2 en paralelo, reintenta con espera creciente ante `OCUPADO` o fallos de red, muestra progreso, velocidad, insertados/duplicados/rechazados y permite pausar. Al terminar llama a `Consultar` y compara el total.
- Bitácora de cada llamada con el sobre enviado y la respuesta.

### `IA.md`

En la raíz. Declara herramienta y modelo, qué partes asistió la IA y qué hizo el estudiante, cómo se verificó el resultado y la responsabilidad del estudiante sobre el contenido. Solo afirma lo que el repositorio permite comprobar; lo que dependa de lo que el estudiante hizo a mano queda redactado como responsabilidad, no como hecho.

## Verificación

- JUnit: validación de registros, conteo de insertados/duplicados/rechazados con PostgreSQL real, idempotencia y duplicados dentro del lote.
- `scripts/verify-soap-masivo.py`: PostgreSQL desechable, JAR real y los 200 000 registros por HTTP/SOAP. Comprueba:
  - Total exacto en BD y por `Consultar`.
  - Reenvío completo: 0 insertados.
  - Clave ausente o errónea (401), lote de 2 001 (Fault) y saturación (503 con 3 o más lotes simultáneos).
  - Memoria del proceso Java y tiempo total.
  - Durante la carga, `GET /api/estado` y `GET /api/clientes` siguen respondiendo.
- Repetir `scripts/verify.py` y las demás suites para demostrar que no hay regresiones.

## Responsabilidad del builder

Elegir nombres exactos de clases y campos del XSD que no estén fijados aquí, el tamaño de lote efectivo si las mediciones aconsejan un valor menor que 2 000, y la técnica concreta de lectura del payload (DOM de Spring WS con lotes acotados es suficiente; StAX solo si la medición lo exige).
