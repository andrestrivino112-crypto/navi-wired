# NAVI WIRED

Proyecto académico de **Lenguajes II**. NAVI WIRED integra un directorio de contactos con una red social local. El módulo Cliente implementa altas, consultas, cambios y bajas con Jakarta Servlet, JDBC y PostgreSQL. El registro usa un servicio SOAP para comprobar el formato y el dígito verificador de la cédula ecuatoriana. Un segundo servicio SOAP, con su propio WSDL, permite que otra aplicación (un sistema externo simulado, con su propio puerto) registre y consulte esos mismos clientes; admite cargas de 200 000 registros por lotes mientras el resto de la aplicación sigue respondiendo.

![Pantalla de acceso de NAVI WIRED](docs/capturas/acceso.webp)

## Guía de revisión

| Qué revisar | Dónde empezar | Qué comprobar |
| --- | --- | --- |
| CRUD de clientes | [Servlet](backend/src/main/java/ec/edu/naviwired/cliente/controller/ClienteServlet.java) · [Servicio](backend/src/main/java/ec/edu/naviwired/cliente/service/ClienteServiceImpl.java) · [Repositorio JDBC](backend/src/main/java/ec/edu/naviwired/cliente/repository/JdbcClienteRepository.java) | Crear y editar un contacto, consultar el listado y eliminarlo. Un correo duplicado devuelve HTTP 409 y un dato inválido, HTTP 400 con un mensaje por campo. |
| Registro por SOAP | [Contrato WSDL](backend/src/main/resources/wsdl/cedula.wsdl) · [Servicio de cédula](backend/src/main/java/ec/edu/naviwired/seguridad/service/CedulaService.java) · [Pruebas](backend/src/test/java/ec/edu/naviwired/seguridad/CedulaServiceTest.java) | El servicio comprueba provincia y dígito verificador. Una respuesta válida genera un reto aritmético de un solo uso asociado a la sesión. |
| Consultas y persistencia | [Esquema SQL](backend/src/main/resources/schema.sql) · [bd.sql completo](docs/bd.sql) · [Mappers MyBatis](backend/src/main/resources/mappers) | Los filtros (incluido el de origen), el orden y la paginación de contactos, publicaciones y personas se resuelven en PostgreSQL. |
| Benchmark de usuarios | [Controladores Java](backend/src/main/java/ec/edu/naviwired/benchmark/controller) · [Medición en React](frontend/src/features/benchmark/api.js) | Desde **Amigos → Benchmark de usuarios**, comparar Spring MVC y un servlet manual sobre la misma consulta. La interfaz muestra mediana y p95 y permite descargar las muestras. |
| SOAP externo y 200 000 registros | [WSDL](backend/src/main/resources/wsdl/externo.wsdl) · [Endpoint](backend/src/main/java/ec/edu/naviwired/externo/soap/ExternoEndpoint.java) · [Sistema externo simulado](simulador/public/index.html) | Seguir [Cómo demostrar todo](#cómo-demostrar-todo-guía-para-calificar), pasos 2 y 3. |
| Tres capas y SOLID | [Arquitectura del SOAP](docs/soap-externo.md#arquitectura-tres-capas-y-solid) · [Arquitectura general](docs/arquitectura.md) · [Prueba de capas](backend/src/test/java/ec/edu/naviwired/ArquitecturaTest.java) | La prueba lee los `import` y falla si el negocio importa SOAP, servlets o JDBC. |
| Declaración de IA | [IA.md](IA.md) | Herramientas usadas, qué hicieron, qué se modificó y cómo se verificó. |

## Ejecutar en local

En Linux se necesita un JDK 25 o superior, Python 3, Node.js 22.12 o superior con npm y las herramientas de PostgreSQL `initdb`, `pg_ctl`, `psql` y `createdb` en el `PATH`. Las notas de voz requieren `ffmpeg` y `ffprobe`. El primer arranque descarga las dependencias de Maven y npm.

```bash
python3 scripts/local.py --open
```

Clona el repositorio y ejecuta ese comando desde su carpeta raíz. Abre la interfaz en **http://127.0.0.1:8086** inicia la API en el puerto **8087** y el sistema externo simulado en el **8088**. En el primer arranque carga datos de demostración; las cuentas `demo_*` no permiten iniciar sesión. El lanzador crea una base PostgreSQL local y guarda sus credenciales y datos en `.runtime/`. Para cerrar las tres aplicaciones, pulsa Ctrl+C. Para detener también PostgreSQL, ejecuta `python3 scripts/local.py --stop-db`.

1. En **Crear cuenta**, introduce un alias y un correo de demostración, por ejemplo `revision@example.test`. Elige una contraseña de al menos ocho caracteres.
2. Usa el número sintético `0100000009` incluido en las pruebas. Pulsa **Verificar cédula**, responde a la suma y completa el registro. La comprobación es algorítmica y el número se descarta después de validarlo.
3. En **Contactos → Nuevo contacto**, crea un registro, búscalo por apellido, cambia el correo y elimínalo. Para probar **Amigos** y **Chats**, crea una segunda cuenta en otra sesión del navegador y acepta la solicitud de amistad.

## Cómo demostrar todo (guía para calificar)

Son unos 15 minutos y un solo comando de arranque. Cada paso dice qué hacer y qué debe verse. Los requisitos de software son los de [Ejecutar en local](#ejecutar-en-local). Todo se hace con la aplicación encendida, salvo los pasos 6 y 7, que tienen su propio comando. La parte SOAP tiene además una guía más detallada, con la consulta de los datos en DBeaver: [soapreadme.md](soapreadme.md).

**Arranque.** Elige una clave para el sistema externo y abre NAVI con ella. La pantalla externa te la pedirá.

```bash
NAVI_SOAP_KEY=clave-de-revision python3 scripts/local.py --open
```

NAVI queda en **http://127.0.0.1:8086**. Si no defines `NAVI_SOAP_KEY`, el backend genera una clave y la imprime en esa terminal, en la línea `Clave SOAP del sistema externo (generada): …`. Ctrl+C cierra la aplicación; los datos permanecen.

| Se pidió | Dónde se demuestra | Código principal |
| --- | --- | --- |
| Transacciones internas por REST o Servlet | Paso 1 | [ClienteServlet](backend/src/main/java/ec/edu/naviwired/cliente/controller/ClienteServlet.java) |
| SOAP: NAVI publica un WSDL con `Consultar` y `Registrar`, y otra aplicación lo consume | Paso 2 | [externo.wsdl](backend/src/main/resources/wsdl/externo.wsdl) · [ExternoEndpoint](backend/src/main/java/ec/edu/naviwired/externo/soap/ExternoEndpoint.java) · [simulador](simulador/public/index.html) |
| Recibir 200 000 datos sin que el sistema se colapse | Paso 3 | [filtros de entrada](backend/src/main/java/ec/edu/naviwired/externo/filter) · [JdbcClienteExternoRepository](backend/src/main/java/ec/edu/naviwired/cliente/repository/JdbcClienteExternoRepository.java) |
| Base de datos bien diseñada (PK, FK, UNIQUE, CHECK, semilla) | Paso 4 | [schema.sql](backend/src/main/resources/schema.sql) · [data.sql](backend/src/main/resources/data.sql) · [bd.sql](docs/bd.sql) |
| Validación en el front, el back y la base | Paso 5 | [soap.js](simulador/public/soap.js) · [ValidadorClienteImpl](backend/src/main/java/ec/edu/naviwired/cliente/service/ValidadorClienteImpl.java) · CHECK de `schema.sql` |
| Estructura en tres capas y arquitectura SOLID | Paso 6 | [docs/soap-externo.md](docs/soap-externo.md#arquitectura-tres-capas-y-solid) |
| Pruebas automáticas | Paso 7 | [scripts/](scripts) |
| Declaración de uso de IA | Paso 8 | [IA.md](IA.md) |

### 1. Transacciones internas por REST o Servlet

Sigue los tres pasos de [Ejecutar en local](#ejecutar-en-local): crea la cuenta, verifica la cédula sintética `0100000009` y, en **Contactos → Nuevo contacto**, crea un registro, búscalo por apellido, cambia el correo y elimínalo. Qué debe verse: **Guardar** permanece deshabilitado mientras haya campos con error, cada acción se refleja en la lista, el contacto queda con origen **NAVI** y repetir un correo muestra el error de duplicado (HTTP 409). El recorrido pasa por `ClienteServlet`, `ClienteService` y `JdbcClienteRepository`, sobre PostgreSQL. Para ver las mismas llamadas sin interfaz, usa la colección de Postman descrita más abajo.

### 2. SOAP: el WSDL de NAVI y el sistema externo

La versión extendida de los pasos 2 a 5, con los datos de conexión de DBeaver, está en [soapreadme.md](soapreadme.md).

1. Comprueba que NAVI publica el contrato:

   ```bash
   curl -s http://127.0.0.1:8086/api/soap/externo.wsdl | grep -o 'operation name="[A-Za-z]*"' | sort -u
   ```

   Debe listar `operation name="Consultar"` y `operation name="Registrar"`.
2. Abre la otra aplicación, con su propio puerto y sin la sesión de NAVI: **http://127.0.0.1:8088**. Escribe la clave `clave-de-revision`. En **Contrato WSDL** debe aparecer «leído correctamente».
3. En **Sistema que envía los datos** elige **SIM-TIENDA**. En **3 · Registrar**, escribe el código `TIE-1` y el correo `sin-arroba`: el campo muestra el error y **Registrar en NAVI** sigue deshabilitado. Corrige el correo a `ana@tienda.test`, añade nombre y apellido y pulsa el botón: `TIE-1` queda guardado.
4. En **2 · Consultar**, busca el código `TIE-1`: devuelve el cliente guardado.
5. En NAVI, abre **Contactos**: el mismo cliente aparece con origen **Tienda en línea simulada · TIE-1**, y el filtro **Origen** permite ver solo los de ese sistema.
6. Una clave incorrecta se rechaza con un mensaje legible (HTTP 401, SOAP Fault). La guía [docs/soap-externo.md](docs/soap-externo.md) describe el contrato, los errores y el formato de los mensajes.

### 3. 200 000 registros sin colapsar

1. En **4 · Carga masiva**, con **SIM-TIENDA**, deja los valores por defecto (200 000 registros, 2 000 por lote, 2 lotes en paralelo) y pulsa **Iniciar carga**. La barra avanza y las cifras se actualizan.
2. Mientras corre, abre otra pestaña en http://127.0.0.1:8086 o ejecuta `curl -s http://127.0.0.1:8086/api/estado`. NAVI sigue respondiendo.
3. Al terminar indica cuántos insertó. Pulsa **Iniciar carga** otra vez: 0 insertados y 200 000 duplicados. Reenviar es seguro porque cada cliente externo se identifica por (origen, código). La pantalla genera los mismos correos para cualquier sistema y el correo es único en NAVI, así que repetir la carga eligiendo **otro** sistema los rechaza.
4. Cómo se protege NAVI:
   - lotes de hasta 2 000 registros y cuerpos de hasta 2 MiB ([TamanoFiltro](backend/src/main/java/ec/edu/naviwired/externo/filter/TamanoFiltro.java));
   - solo 2 lotes a la vez de las 6 conexiones de la base; el tercero recibe HTTP 503 con `Retry-After` y la pantalla espera y reintenta ([ConcurrenciaFiltro](backend/src/main/java/ec/edu/naviwired/externo/filter/ConcurrenciaFiltro.java));
   - una sola sentencia SQL por lote, atómica y sin duplicar ([JdbcClienteExternoRepository](backend/src/main/java/ec/edu/naviwired/cliente/repository/JdbcClienteExternoRepository.java));
   - `GET /api/clientes` sin parámetros devuelve como máximo 1 000 filas e informa el total en `X-Total-Clientes`.
5. La misma prueba, automática, contra el JAR real con 384 MB de heap:

   ```bash
   python3 scripts/verify-soap-masivo.py
   ```

   Debe terminar en `TODO CORRECTO`. En la última ejecución, 200 000 registros tardaron 7,0 s, la API respondió siempre (62 sondeos, máximo 67 ms) y, con 12 lotes simultáneos, 10 recibieron 503 y 2 se aceptaron.

### 4. Base de datos bien diseñada

Con la aplicación encendida, abre `psql` contra la base local. La contraseña está en `.runtime/postgres/connection.json` y el puerto es 55439, o el valor de `NAVI_PG_PORT`.

```bash
export PGPASSWORD=$(python3 -c "import json; print(json.load(open('.runtime/postgres/connection.json'))['password'])")
PSQL="psql -h 127.0.0.1 -p 55439 -U navi navi_wired"
$PSQL -c '\d cliente' -c 'SELECT codigo, nombre, tipo FROM origen ORDER BY id' -c 'SELECT count(*) FROM cliente'
```

Qué debe verse:

- **PK**: `cliente_pkey` sobre `id`.
- **FK**: `origen_id` apunta a `origen(id)`.
- **UNIQUE**: el correo, y `(origen_id, codigo_externo)`, que hace idempotente el reenvío.
- **CHECK**: nombre y apellido no vacíos, correo en minúsculas y con formato válido, teléfono y formato del código externo.
- **Semilla**: cinco orígenes (NAVI y cuatro sistemas simulados) y filas de demostración. Se cargan al arrancar y se pueden ejecutar varias veces sin duplicar nada.

[docs/bd.sql](docs/bd.sql) reúne esquema y semilla para crear la base desde cero; una prueba exige que coincida con lo que ejecuta la aplicación.

### 5. Validación en el front, el back y la base

Las mismas reglas se aplican en tres sitios. Un archivo de casos ([validacion.json](backend/src/test/resources/cliente/validacion.json)) lo leen las pruebas de Java y de JavaScript.

- **Front**: es lo que viste en el paso 2.3. Para saltártelo, marca **Enviar sin validar**.
- **Back**: envía por SOAP un registro con el correo roto, sin usar la pantalla:

  ```bash
  curl -s http://127.0.0.1:8086/api/soap/externo -H 'Content-Type: text/xml' -H 'X-Api-Key: clave-de-revision' \
    --data '<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><Registrar xmlns="urn:naviwired:externo"><sistema>SIM-TIENDA</sistema><registro><codigoExterno>MAL-1</codigoExterno><nombre>Ana</nombre><apellido>Paz</apellido><correo>sin-arroba</correo></registro></Registrar></s:Body></s:Envelope>'
  ```

  La respuesta es un SOAP Fault `Client` que señala el registro y el campo, y no se guarda nada del mensaje.
- **Base de datos**: inserta saltándote también el back (usa las variables del paso 4):

  ```bash
  $PSQL -c "INSERT INTO cliente(nombre,apellido,correo,origen_id) SELECT 'Ana','Paz','A@B.CO',id FROM origen WHERE codigo='NAVI'"
  ```

  PostgreSQL responde `violates check constraint "cliente_correo_check"`.

### 6. Tres capas y SOLID

El formulario de NAVI y el sistema externo terminan en el **mismo** `ClienteService`, así que las reglas no se duplican:

```
React → ClienteServlet ─────────────────────────┐                         PRESENTACIÓN
Sistema externo → filtros → ExternoEndpoint ────┤
                                    ClienteService (interfaz)
             ClienteServiceImpl → ClasificadorLote → ValidadorCliente      NEGOCIO
      ClienteRepository · ClienteExternoRepository · OrigenRepository (interfaces)
                         implementaciones JDBC → PostgreSQL                DATOS
```

La regla de capas se comprueba con una prueba que lee los `import` del código:

```bash
python3 scripts/test-externo.py --prueba ArquitecturaTest
```

Debe terminar con `Tests run: 9, Failures: 0` y `BUILD SUCCESS`. El detalle está en [docs/soap-externo.md](docs/soap-externo.md#arquitectura-tres-capas-y-solid).

### 7. Pruebas automáticas

Cada comando crea su propio PostgreSQL temporal y no toca los datos de la demostración. Los que usan el JAR (`verify-queries.py` y siguientes) necesitan haber ejecutado antes `verify.py`.

| Comando | Qué comprueba | Resultado esperado |
| --- | --- | --- |
| `python3 scripts/verify.py` | JUnit completo y contrato HTTP de la aplicación | 150 pruebas JUnit y 101 comprobaciones HTTP |
| `python3 scripts/test-externo.py` | Esquema, SOAP, filtros y datos del sistema externo | 40 pruebas, `BUILD SUCCESS` |
| `node --test simulador/test/soap.test.mjs` | La biblioteca del sistema externo, con el mismo archivo de casos que Java | 11 pruebas |
| `python3 -m unittest discover -s simulador/test` | El servidor del sistema externo | 9 pruebas |
| `python3 scripts/verify-soap-masivo.py` | 200 000 registros por SOAP, reenvío, saturación y reinicio | `TODO CORRECTO` |
| `verify-queries.py`, `verify-benchmark.py`, `verify-social.py`, `verify-reactions.py` | Consultas, benchmark, funciones sociales y reacciones | `APROBADO` / `OK` |
| `verify-separation.py`, `verify-share.py` | Separación entre frontend y API, y acceso compartido | `APROBADO` |
| `python3 scripts/visual.py` (requiere Chromium y Playwright; `--help` lista los recorridos) | La interfaz en un navegador real | `OK` en cada paso |

### 8. Declaración de uso de IA

[IA.md](IA.md) declara qué herramientas de IA se usaron, qué hicieron, qué se les pidió, qué código existente se modificó y cómo se verificó su trabajo.

## Conclusión

Un solo modelo de clientes atiende a dos caminos de entrada: el formulario propio por Servlet y JSON, y otro sistema por un contrato SOAP. Las reglas viven en el servicio y la base las repite como última barrera, y el tamaño de lote y la concurrencia acotada permiten recibir una carga grande sin dejar sin conexiones al resto de la aplicación.

## Capturas de la aplicación

Las vistas de escritorio y móvil proceden de sesiones de prueba con datos ficticios. Pulsa una captura para verla a tamaño completo.

| Directorio de contactos | Benchmark REST y Servlet |
| --- | --- |
| [![Contactos de prueba filtrados y ordenados por nombre](docs/capturas/contactos.webp)](docs/capturas/contactos.webp) | [![Mediana y percentil 95 de las dos rutas en una ejecución local](docs/capturas/benchmark.webp)](docs/capturas/benchmark.webp) |

<details>
<summary>Ver la conversación móvil con una imagen y una nota de voz</summary>

<a href="docs/capturas/chat-movil.webp"><img src="docs/capturas/chat-movil.webp" width="285" alt="Chat entre dos cuentas de prueba con mensaje de texto, imagen y reproductor de audio"></a>

</details>

## Pruebas

**Última verificación (11 de diciembre de 2026).** Pasaron 150 pruebas JUnit, las comprobaciones HTTP de las cinco suites, 20 pruebas del sistema externo simulado y la carga de 200 000 registros contra el JAR real.

**Resultado de la entrega (3 de diciembre de 2026).** Pasaron 37 pruebas JUnit y 277 comprobaciones HTTP con PostgreSQL temporal. De estas últimas, 101 corresponden a la suite principal, 48 a consultas, 34 al benchmark, 56 a funciones sociales y 38 a reacciones.

Desde la raíz del repositorio, ejecuta la suite principal. Crea un PostgreSQL temporal, compila el backend con Maven Wrapper, ejecuta JUnit y comprueba el contrato HTTP, el registro SOAP y la persistencia tras reiniciar la aplicación.

```bash
python3 scripts/verify.py
```

Después puedes ejecutar cada prueba de integración por separado. La prueba social utiliza también el frontend y las herramientas de audio.

```bash
python3 scripts/verify-queries.py
python3 scripts/verify-benchmark.py
python3 scripts/verify-social.py
python3 scripts/verify-reactions.py
```

Para revisar la API desde Postman, importa la colección y el entorno local con la aplicación en marcha. Ejecuta la carpeta **Recorrido JSON verificable** en orden. Crea dos cuentas de demostración y conserva los registros generados en esa instancia. [Colección Postman](docs/postman/navi-wired.postman_collection.json) · [Entorno local](docs/postman/local.postman_environment.json)
