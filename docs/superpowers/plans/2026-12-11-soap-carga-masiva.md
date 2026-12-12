# SOAP externo con carga masiva de 200 000 registros: plan de implementación

> **Para quien implemente:** SUB-SKILL REQUERIDA: usa superpowers:subagent-driven-development (recomendada) o superpowers:executing-plans para ejecutar este plan tarea por tarea. Los pasos usan casillas (`- [ ]`).

**Objetivo:** NAVI WIRED publica un WSDL con `Consultar` y `Registrar`, una pantalla aparte simula el sistema externo que lo consume y el sistema absorbe 200 000 registros en lotes sin colapsar; además se entrega `IA.md`.

**Arquitectura:** módulo nuevo `ec.edu.naviwired.externo` (Endpoint SOAP → Service → Repository JDBC) con tablas nuevas. Un filtro propio autentica por `X-Api-Key`, limita el tamaño del cuerpo y reparte 2 permisos de ingesta antes de que Spring WS lea nada. La pantalla externa es HTML/JS estático bajo `frontend/public/assets/externo/`.

**Tecnología:** Spring Boot 4.1.2 y Spring Web Services (ya en el POM), JDBC, PostgreSQL, JUnit 5, JavaScript ES modules y `node --test`, Python para los ejecutores de prueba.

**Spec:** [docs/superpowers/specs/2026-12-11-soap-carga-masiva-design.md](../specs/2026-12-11-soap-carga-masiva-design.md)

## Restricciones globales

- **No se modifica nada ya entregado.** Única edición permitida a código existente: la rama aditiva en `backend/src/main/java/ec/edu/naviwired/seguridad/filter/SeguridadFilter.java` (Tarea 5). No se tocan `schema.sql`, `application*.properties`, `pom.xml`, `frontend/server.py`, `vite.config.js`, el README ni los scripts existentes. `git status` debe mostrar solo archivos nuevos más esa edición (y el `README.md` que ya estaba modificado antes de empezar, sin tocar).
- No se hacen commits: el usuario no los ha pedido.
- Espacio de nombres SOAP: `urn:naviwired:externo`. Ruta del servicio: `POST /api/soap/externo`. WSDL: `GET /api/soap/externo.wsdl`. Estilo document/literal.
- Límites: lote de 1 a **2000** registros; cuerpo de como máximo **2 MiB** (2 097 152 bytes) con `Content-Length` conocido; **2** lotes simultáneos; hasta **20** rechazos y **20** resultados de consulta por respuesta.
- Cabecera `X-Api-Key` comparada en tiempo constante con la variable de entorno `NAVI_SOAP_KEY`; si falta o está en blanco, se genera una clave aleatoria al arrancar y se escribe una vez en el log.
- Faults: `Client` para clave incorrecta (HTTP 401), cuerpo grande o sin longitud (413) y datos del mensaje inválidos; `Server` con detalle `OCUPADO` y `Retry-After: 1` para saturación (503).
- Reglas de validación de un registro (idénticas en Java, JavaScript y CHECK de PostgreSQL): `codigoExterno` obligatorio, 1 a 40 caracteres de `[A-Za-z0-9._-]`; `nombre` y `apellido` obligatorios, máximo 80; `correo` obligatorio, máximo 120, formato `^[^\s@]+@[^\s@]+\.[^\s@]+$` (se guarda en minúsculas); `telefono` opcional, máximo 20, mismo patrón que `ClienteService`.
- Los textos de usuario, mensajes de error e identificadores van en español, como el resto del proyecto.
- Las pruebas con PostgreSQL usan `@EnabledIfEnvironmentVariable(named="TEST_DB_URL", matches=".*navi_junit$")` y aplican ellas mismas `schema-all.sql` y `data-all.sql`, porque `scripts/verify.py` solo aplica `schema.sql` a esa base. Cada prueba limpia lo que crea.

## Enfoque de revisión

Entradas que el spec implica y que los usuarios reales sí envían. Cada línea tiene su prueba en la tarea indicada:

1. Nombres con `&`, `<`, comillas, acentos y emoji viajan íntegros en el sobre y la respuesta (Tarea 4 y Tarea 6).
2. Un lote con el mismo `codigoExterno` repetido no falla: cuenta como duplicado (Tarea 3).
3. Reenviar el mismo lote tras un timeout no inserta nada y no devuelve error (Tarea 3 y Tarea 8).
4. Cuerpo sin `Content-Length` (troceado) o de más de 2 MiB se rechaza sin leerlo (Tarea 5).
5. Si el procesamiento lanza una excepción, el permiso de ingesta se libera; si no, tras dos fallos el servicio quedaría saturado para siempre (Tarea 5).

Los límites exactos 0, 1, 2000 y 2001 registros se prueban en la Tarea 3.

---

## Mapa de archivos

Nuevos, bajo `backend/src/main/`:
- `resources/schema-all.sql`, `resources/data-all.sql`, `resources/wsdl/externo.wsdl`
- `java/ec/edu/naviwired/externo/`: `model/RegistroExterno`, `dto/request/{RegistrarRequest,RegistroExternoRequest,ConsultarRequest}`, `dto/response/{LoteResponse,Rechazo,ConsultaResponse,RegistroExternoResponse}`, `mapper/ExternoDtoMapper`, `service/{ExternoService,ValidacionExterno,LoteInvalidoException,SistemaDesconocidoException}`, `repository/{ExternoRepository,JdbcExternoRepository}`, `soap/ExternoEndpoint`, `filter/ExternoFiltro`, `config/ExternoConfig`

Nuevos, bajo `backend/src/test/`: `java/ec/edu/naviwired/externo/` (`EsquemaExterno`, `ExternoEsquemaTest`, `ValidacionExternoTest`, `ExternoServiceTest`, `JdbcExternoRepositoryTest`, `ExternoEndpointTest`, `ExternoFiltroTest`, `SeguridadFilterExternoTest`) y `resources/externo/validacion.json`.

Nuevos, frontend: `frontend/public/assets/externo/{index.html,externo.css,externo.js,soap.js}` y `frontend/test/externo.test.mjs`.

Nuevos, raíz: `scripts/test-externo.py`, `scripts/verify-soap-masivo.py`, `docs/soap-externo.md`, `IA.md`.

---

### Tarea 1: Esquema, semilla y ejecutor de pruebas con PostgreSQL

**Archivos:**
- Crear: `backend/src/main/resources/schema-all.sql`, `backend/src/main/resources/data-all.sql`
- Crear: `backend/src/test/java/ec/edu/naviwired/externo/EsquemaExterno.java`, `ExternoEsquemaTest.java`
- Crear: `scripts/test-externo.py`

**Interfaces:**
- Produce: tablas `sistema_externo(id BIGSERIAL PK, codigo VARCHAR(30) UNIQUE, nombre VARCHAR(80), activo BOOLEAN)` y `registro_externo(id BIGSERIAL PK, sistema_id BIGINT FK, codigo_externo VARCHAR(40), nombre VARCHAR(80), apellido VARCHAR(80), correo VARCHAR(120), telefono VARCHAR(20), recibido_en TIMESTAMPTZ)`.
- Produce: `EsquemaExterno.aplicar(javax.sql.DataSource)` (clase de prueba) que ejecuta `schema-all.sql` y luego `data-all.sql` con `ScriptUtils.executeSqlScript`.
- Produce: `python3 scripts/test-externo.py [--arranque] [--prueba PATRON]` crea un PostgreSQL desechable, aplica `schema.sql`, `schema-all.sql` y `data-all.sql`, y ejecuta `./mvnw --batch-mode -q test -Dtest=PATRON -Dsurefire.failIfNoSpecifiedTests=false` con `TEST_DB_URL/USER/PASSWORD` apuntando a la base `navi_junit` (por defecto `PATRON=Externo*Test`, más `ValidacionExternoTest`, separados por coma). Con `--arranque` además compila el JAR (`./mvnw --batch-mode -q -DskipTests package`), lo arranca con `support.app` contra otra base vacía y comprueba por `psql` que `SELECT count(*) FROM sistema_externo` da 2 **sin** haber aplicado los scripts a mano.

- [ ] **Paso 1: Escribir la prueba que falla.** `ExternoEsquemaTest` (gated por `TEST_DB_URL`), con `@BeforeAll` que conecta con `DriverManagerDataSource` como `PostgresRepositoryTest` y llama `EsquemaExterno.aplicar(ds)`:
  - `siembraDosSistemasYEsIdempotente`: tras aplicar dos veces, `SELECT codigo FROM sistema_externo ORDER BY codigo` es `[SIM-FACT, SIM-SUCURSAL]` y `registro_externo` no tiene filas sembradas.
  - `checkRechazaCorreoConMayusculas`: insertar `correo='A@B.CO'` falla con SQLState `23514`.
  - `checkRechazaCorreoSinFormato`: `correo='sin-arroba'` falla con `23514`.
  - `checkRechazaCodigoConEspacios`: `codigo_externo='con espacio'` falla con `23514`.
  - `checkRechazaTelefonoInvalido`: `telefono='abc'` falla con `23514`; `''` y `'+593 (2) 555-0000 ext. 12'` se aceptan.
  - `uniqueRechazaMismoCodigoEnElMismoSistema`: dos inserciones con igual `(sistema_id, codigo_externo)` fallan con `23505`; el mismo código en el otro sistema se acepta.
  - `fkRechazaSistemaInexistente`: `sistema_id = Long.MAX_VALUE` falla con `23503`.
  Cada prueba borra por `DELETE FROM registro_externo WHERE codigo_externo LIKE 'T1-%'` y usa códigos con ese prefijo.

- [ ] **Paso 2: Escribir `scripts/test-externo.py`** con los parámetros descritos, reutilizando `support.postgres/database/run/app/stop/free_port`. Sin `--arranque` usa solo la base `navi_junit`.

- [ ] **Paso 3: Ejecutar y ver el fallo.** Ejecuta `python3 scripts/test-externo.py --prueba ExternoEsquemaTest`. Esperado: FALLA (los scripts SQL no existen, `EsquemaExterno` no compila o `ScriptUtils` no encuentra el recurso).

- [ ] **Paso 4: Crear `schema-all.sql` y `data-all.sql`.** Todo con `IF NOT EXISTS` / `ON CONFLICT DO NOTHING`. DDL fijado por el spec:
  ```sql
  CREATE TABLE IF NOT EXISTS sistema_externo (
      id BIGSERIAL PRIMARY KEY,
      codigo VARCHAR(30) NOT NULL UNIQUE CHECK (codigo ~ '^[A-Z0-9_-]{3,30}$'),
      nombre VARCHAR(80) NOT NULL CHECK (length(trim(nombre)) > 0),
      activo BOOLEAN NOT NULL DEFAULT TRUE
  );
  CREATE TABLE IF NOT EXISTS registro_externo (
      id BIGSERIAL PRIMARY KEY,
      sistema_id BIGINT NOT NULL REFERENCES sistema_externo(id),
      codigo_externo VARCHAR(40) NOT NULL CHECK (codigo_externo ~ '^[A-Za-z0-9._-]+$'),
      nombre VARCHAR(80) NOT NULL CHECK (length(trim(nombre)) > 0),
      apellido VARCHAR(80) NOT NULL CHECK (length(trim(apellido)) > 0),
      correo VARCHAR(120) NOT NULL CHECK (correo = lower(correo) AND correo ~ '^[^\s@]+@[^\s@]+\.[^\s@]+$'),
      telefono VARCHAR(20) NOT NULL DEFAULT '' CHECK (telefono = '' OR telefono ~* '^\+?[ ().-]*[0-9][0-9 ().-]*((ext\.?|x) *[0-9]+)?$'),
      recibido_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
      UNIQUE (sistema_id, codigo_externo)
  );
  CREATE INDEX IF NOT EXISTS registro_externo_correo_idx ON registro_externo (sistema_id, correo);
  ```
  `data-all.sql`: `INSERT INTO sistema_externo(codigo,nombre) VALUES ('SIM-FACT','Facturación simulada'),('SIM-SUCURSAL','Sucursal remota simulada') ON CONFLICT (codigo) DO NOTHING;`

- [ ] **Paso 5: Ejecutar y ver que pasa.** `python3 scripts/test-externo.py --prueba ExternoEsquemaTest`. Esperado: 7 pruebas en verde.

- [ ] **Paso 6: Comprobar la carga automática de Spring Boot.** `python3 scripts/test-externo.py --arranque --prueba ExternoEsquemaTest`. Esperado: imprime `sistema_externo: 2 filas tras el arranque`. Si Spring Boot **no** carga `schema-all.sql`/`data-all.sql`, no edites `application.properties`: añade en `externo/config/ExternoConfig` un bean `@Bean @DependsOnDatabaseInitialization InitializingBean externoEsquema(DataSource ds)` que ejecute los dos scripts con `ScriptUtils`, y repite este paso.

---

### Tarea 2: Registro externo, DTO y validación compartida

**Archivos:**
- Crear: `externo/model/RegistroExterno.java`, `externo/dto/request/RegistroExternoRequest.java`, `externo/service/ValidacionExterno.java`
- Crear: `backend/src/test/resources/externo/validacion.json`, `backend/src/test/java/ec/edu/naviwired/externo/ValidacionExternoTest.java`

**Interfaces:**
- Produce: `record RegistroExterno(String codigoExterno, String nombre, String apellido, String correo, String telefono)` (valores ya normalizados).
- Produce: `record RegistroExternoRequest(String codigoExterno, String nombre, String apellido, String correo, String telefono)` (valores tal como llegan).
- Produce: `ValidacionExterno.campo(String campo, String valor)`: lanza `IllegalArgumentException` con mensaje en español si el valor no cumple las reglas de ese campo (`codigoExterno|nombre|apellido|correo|telefono`); `valor` nulo es inválido salvo en `telefono`. `ValidacionExterno.registro(RegistroExternoRequest r) -> RegistroExterno`: valida los cinco campos con `campo(...)` y devuelve el registro normalizado (recortado, correo en minúsculas, teléfono nulo → `""`). Reutiliza `shared.exception.Validacion` donde encaje.
- Produce: el archivo `validacion.json` con casos `{"campo","valor","valido"}` o `{"campo","repetir":["x",81],"valido"}`; lo leerán también las pruebas de JavaScript (Tarea 6).

- [ ] **Paso 1: Escribir `validacion.json`** con al menos estos casos: `codigoExterno` `EXT-000001` válido, vacío no, `con espacio` no, 41 caracteres no, `ñandú` no, 40 caracteres sí; `nombre` y `apellido` `María` sí, `"   "` no, 80 caracteres sí, 81 no; `correo` `a@b.co` sí, `A@B.CO` sí (la normalización lo pasa a minúsculas), `sin-arroba` no, `a@b` no, `a b@c.co` no, 121 caracteres no; `telefono` vacío sí, `0991112233` sí, `+593 (2) 555-0000 ext. 12` sí, `abc` no, 21 caracteres no.

- [ ] **Paso 2: Escribir `ValidacionExternoTest`** con un `@TestFactory` que recorre `validacion.json` (Jackson `tools.jackson.databind.json.JsonMapper`) y afirma `assertDoesNotThrow` o `assertThrows(IllegalArgumentException.class, …)` según `valido`; más `registroNormalizaCorreoYTelefono`: `registro(new RegistroExternoRequest(" EXT-1 "," María ","Pérez","  A@B.CO ",null))` devuelve `RegistroExterno("EXT-1","María","Pérez","a@b.co","")`.

- [ ] **Paso 3: Ejecutar y ver el fallo.** `python3 scripts/test-externo.py --prueba ValidacionExternoTest`. Esperado: FALLA por clases inexistentes.

- [ ] **Paso 4: Implementar `ValidacionExterno`, `RegistroExterno` y `RegistroExternoRequest`** según las firmas. El patrón de teléfono es el de `ClienteService.validar` copiado como constante; el de `codigoExterno` es `[A-Za-z0-9._-]{1,40}`.

- [ ] **Paso 5: Ejecutar y ver que pasa.** Mismo comando. Esperado: todas las pruebas en verde.

---

### Tarea 3: Repositorio JDBC y servicio de lotes

**Archivos:**
- Crear: `externo/repository/ExternoRepository.java`, `externo/repository/JdbcExternoRepository.java`
- Crear: `externo/dto/request/RegistrarRequest.java`, `externo/dto/request/ConsultarRequest.java`, `externo/dto/response/{LoteResponse,Rechazo,ConsultaResponse,RegistroExternoResponse}.java`, `externo/mapper/ExternoDtoMapper.java`
- Crear: `externo/service/ExternoService.java`, `LoteInvalidoException.java`, `SistemaDesconocidoException.java`
- Crear: `ExternoServiceTest.java`, `JdbcExternoRepositoryTest.java` (en `backend/src/test/java/ec/edu/naviwired/externo/`)

**Interfaces:**
- Consume: `RegistroExterno`, `RegistroExternoRequest`, `ValidacionExterno.registro` (Tarea 2); `cliente.repository.AccesoDatosException(String, Throwable)` para errores SQL.
- Produce `ExternoRepository`:
  - `Optional<Long> idSistemaActivo(String codigo)`
  - `int insertarLote(long sistemaId, List<RegistroExterno> registros)` → filas realmente insertadas
  - `long contar(long sistemaId)`
  - `List<RegistroExterno> buscar(long sistemaId, String codigoExterno, String correo, int limite)` (ambos criterios opcionales; si ambos son nulos devuelve lista vacía)
- Produce `record RegistrarRequest(String sistema, List<RegistroExternoRequest> registros)`, `record ConsultarRequest(String sistema, String codigoExterno, String correo)`, `record Rechazo(int posicion, String codigoExterno, String motivo)`, `record LoteResponse(int recibidos, int insertados, int duplicados, int rechazados, List<Rechazo> rechazos)`, `record RegistroExternoResponse(String codigoExterno, String nombre, String apellido, String correo, String telefono)`, `record ConsultaResponse(long total, List<RegistroExternoResponse> registros)`.
- Produce `ExternoService(ExternoRepository repo)` (`@Service`): `LoteResponse registrar(RegistrarRequest r)` y `ConsultaResponse consultar(ConsultarRequest r)`; constantes públicas `MAX_LOTE = 2000`, `MAX_RECHAZOS = 20`, `MAX_RESULTADOS = 20`.
- Produce `LoteInvalidoException` y `SistemaDesconocidoException` (ambas `RuntimeException`, constructor `(String mensaje)`), anotadas `@SoapFault(faultCode = FaultCode.CLIENT)` de Spring WS.

**Reglas del servicio (las fija el spec):** `registros` nulo, vacío o con más de 2000 elementos lanza `LoteInvalidoException`; `sistema` inexistente o inactivo lanza `SistemaDesconocidoException`. Un registro inválido se rechaza sin tumbar el lote; `posicion` es la base 1 dentro del lote y `Rechazo.codigoExterno` el que llegó (puede ser nulo). Los repetidos dentro del lote (mismo `codigoExterno` ya aceptado antes en ese lote) cuentan como duplicados. `insertados` sale de `insertarLote`; `duplicados` = repetidos del lote + (válidos únicos − insertados). Debe cumplirse siempre `recibidos = insertados + duplicados + rechazados`. `rechazos` contiene como máximo 20 elementos, aunque `rechazados` cuente todos. `consultar` sin criterio devuelve solo el `total`; con criterio añade hasta 20 coincidencias, el correo se normaliza a minúsculas.

- [ ] **Paso 1: Escribir `ExternoServiceTest`** (sin base de datos, con un `ExternoRepository` falso en memoria definido dentro de la prueba que cuenta llamadas y respeta unicidad `(sistema, codigo)`):
  - `loteVacioNuloOMayorDe2000LanzaLoteInvalido`: 0, `null` y 2001 registros lanzan `LoteInvalidoException`; 1 y **exactamente 2000** se aceptan.
  - `sistemaDesconocidoOInactivoLanza`: `SistemaDesconocidoException`.
  - `cuentaInsertadosDuplicadosYRechazados`: lote con 3 válidos, 1 con correo inválido y 1 con `codigoExterno` repetido del lote → `recibidos=5, insertados=3, duplicados=1, rechazados=1`, y `rechazos` tiene un elemento con `posicion` 4 y un `motivo` no vacío.
  - `reenviarElMismoLoteInsertaCero`: el segundo `registrar` del mismo lote da `insertados=0, duplicados=N, rechazados=0`.
  - `rechazosSeLimitanAVeinte`: 50 inválidos → `rechazados=50` y `rechazos.size()==20`.
  - `invarianteDeConteo`: para cada caso anterior, `recibidos == insertados+duplicados+rechazados`.
  - `caracteresEspecialesSePreservan`: nombre `Zoë <&> "O'Neil" 😀` llega intacto al repositorio.
  - `consultarNormalizaCorreoYLimitaResultados`.

- [ ] **Paso 2: Escribir `JdbcExternoRepositoryTest`** (gated; `@BeforeAll` aplica `EsquemaExterno.aplicar(ds)`; usa el sistema `SIM-FACT` y códigos con prefijo `T3-`; `@AfterEach` borra por ese prefijo):
  - `insertaDosMilYReenviarInsertaCero`: `insertarLote` de 2000 devuelve 2000, de nuevo devuelve 0 y `contar` sube exactamente 2000.
  - `repetidosDentroDelLoteSoloInsertanUno`: dos registros con igual código en el mismo `insertarLote` → devuelve 1, sin excepción.
  - `loteConFilaInvalidaNoInsertaNada`: un lote donde el último registro viola el CHECK (correo en mayúsculas, saltando el servicio) lanza `AccesoDatosException` y `contar` no cambia.
  - `buscaPorCodigoYPorCorreo`: `buscar` por cada criterio devuelve el registro; sin criterios, lista vacía; respeta `limite`.
  - `sistemaActivoYDesconocido`: `idSistemaActivo("SIM-FACT")` presente; `idSistemaActivo("NO-EXISTE")` vacío; tras `UPDATE sistema_externo SET activo=false` el sistema sembrado deja de ser activo (restaurar en `finally`).

- [ ] **Paso 3: Ejecutar y ver el fallo.** `python3 scripts/test-externo.py --prueba 'ExternoServiceTest,JdbcExternoRepositoryTest'`. Esperado: FALLA por clases inexistentes.

- [ ] **Paso 4: Implementar los DTO, `ExternoRepository`, `JdbcExternoRepository` y `ExternoService`.** `JdbcExternoRepository(DataSource)` (`@Repository`) sigue el estilo de `JdbcClienteRepository` (try-with-resources, `SQLException` → `AccesoDatosException`). `insertarLote` es **una sola sentencia** por lote:
  ```sql
  INSERT INTO registro_externo(sistema_id,codigo_externo,nombre,apellido,correo,telefono)
  SELECT ?, t.c, t.n, t.a, t.m, t.t
  FROM unnest(?::text[],?::text[],?::text[],?::text[],?::text[]) AS t(c,n,a,m,t)
  ON CONFLICT (sistema_id, codigo_externo) DO NOTHING
  ```
  con `connection.createArrayOf("text", …)`; `executeUpdate()` es el número de insertados. No se usan inserciones fila a fila.

- [ ] **Paso 5: Ejecutar y ver que pasa.** Mismo comando. Esperado: todo en verde.

---

### Tarea 4: Contrato WSDL y endpoint SOAP

**Archivos:**
- Crear: `backend/src/main/resources/wsdl/externo.wsdl`, `externo/soap/ExternoEndpoint.java`, `externo/mapper/ExternoDtoMapper.java` (completar si la Tarea 3 lo dejó mínimo)
- Crear: `backend/src/test/java/ec/edu/naviwired/externo/ExternoEndpointTest.java`

**Interfaces:**
- Consume: `ExternoService.registrar/consultar`, DTOs de la Tarea 3.
- Produce: `ExternoEndpoint(ExternoService)` (`@Endpoint`) con `@PayloadRoot(namespace="urn:naviwired:externo", localPart="Registrar")` → `Element registrar(@RequestPayload Element)` y `localPart="Consultar"` → `Element consultar(@RequestPayload Element)`.
- Produce el esquema XML (todos los elementos en `urn:naviwired:externo`, `elementFormDefault="qualified"`):
  - `Consultar`: `sistema` (string), `codigoExterno` (opcional), `correo` (opcional).
  - `ConsultarResponse`: `total` (long), `registro` (0..20) con `codigoExterno, nombre, apellido, correo, telefono`.
  - `Registrar`: `sistema`, y `registro` (1..2000) con `codigoExterno, nombre, apellido, correo, telefono (opcional)`.
  - `RegistrarResponse`: `recibidos, insertados, duplicados, rechazados` (int), `rechazo` (0..20) con `posicion` (int), `codigoExterno` (opcional), `motivo`.
  - `portType ExternoPortType` con las dos operaciones, `binding ExternoBinding` (document/literal, `soapAction="urn:naviwired:externo:Consultar"` y `…:Registrar`), `service ExternoService` con `soap:address location="/api/soap/externo"`, igual que `cedula.wsdl`.

- [ ] **Paso 1: Escribir `ExternoEndpointTest`** (sin base de datos: `ExternoService` real sobre un repositorio falso en memoria; XML parseado con `DocumentBuilderFactory` con `setNamespaceAware(true)`):
  - `registrarDevuelveLosConteos`: un `Registrar` con 2 registros válidos y 1 con correo `sin-arroba` produce `RegistrarResponse` con `recibidos=3`, `insertados=2`, `rechazados=1` y un `rechazo` con `posicion=3`.
  - `caracteresEspecialesHacenElViajeCompleto`: el sobre lleva `Zoë &amp; &lt;Co&gt; "x" 😀` como nombre; tras `registrar` y luego `consultar` por `codigoExterno`, el `nombre` del XML de respuesta, ya decodificado, es exactamente `Zoë & <Co> "x" 😀`.
  - `faltaSistemaLanzaLoteInvalido` y `sinRegistrosLanzaLoteInvalido`: lanzan la excepción anotada con `@SoapFault`.
  - `consultarSinCriterioDevuelveSoloElTotal`.
  - `elWsdlEsXmlBienFormadoConAmbasOperaciones`: parsea `externo.wsdl` desde el classpath y encuentra `portType/operation` con `name` `Consultar` y `Registrar` y `soap:address` con `location="/api/soap/externo"`.

- [ ] **Paso 2: Ejecutar y ver el fallo.** `python3 scripts/test-externo.py --prueba ExternoEndpointTest`. Esperado: FALLA.

- [ ] **Paso 3: Escribir `externo.wsdl` y `ExternoEndpoint`** siguiendo `CedulaEndpoint` (lee con `getElementsByTagNameNS`, comprobando que `sistema` es hijo directo del payload; construye la respuesta con `createElementNS` y `setTextContent`, que escapa el texto). Los registros se leen en orden, sin DOM auxiliar.

- [ ] **Paso 4: Ejecutar y ver que pasa.** Mismo comando. Esperado: verde.

- [ ] **Paso 5: Comprobar que Spring WS convierte las excepciones en Fault.** Se verifica con HTTP real en la Tarea 8. Si ahí la respuesta a un lote de 2001 no es un `Fault` con `faultcode` `Client`, registra en `ExternoConfig` un `@Bean SoapFaultAnnotationExceptionResolver` con `setOrder(1)`.

---

### Tarea 5: Filtro de entrada, saturación y apertura en `SeguridadFilter`

**Archivos:**
- Crear: `externo/filter/ExternoFiltro.java`, `externo/config/ExternoConfig.java`
- Modificar: `backend/src/main/java/ec/edu/naviwired/seguridad/filter/SeguridadFilter.java` (una rama, justo después de `res.setHeader("Cache-Control","no-store");`)
- Crear: `ExternoFiltroTest.java`, `SeguridadFilterExternoTest.java`

**Interfaces:**
- Produce: `ExternoFiltro(String claveEsperada, int permisos) implements jakarta.servlet.Filter` y `static final int MAX_CUERPO = 2 * 1024 * 1024`. Orden de comprobaciones en `doFilter`: (1) clave, (2) `Content-Length` conocido y ≤ `MAX_CUERPO`, (3) `Semaphore.tryAcquire()` y `finally { release }` alrededor de `chain.doFilter`. Responde errores con un XML SOAP 1.1 Fault, `Content-Type: text/xml; charset=utf-8`, estados 401, 413 y 503 (este con `Retry-After: 1` y `<detail><codigo>OCUPADO</codigo></detail>`).
- Produce `ExternoConfig` con un `@Bean FilterRegistrationBean<ExternoFiltro>` para el patrón exacto `/api/soap/externo`, `setOrder(2)`, que lee `@Value("${NAVI_SOAP_KEY:}") String clave`, genera 32 bytes aleatorios en Base64 URL si está en blanco y escribe `Clave SOAP del sistema externo (generada): …` con `LOG.info` una sola vez, y usa `permisos = 2`.
- Rama nueva en `SeguridadFilter`, que deja pasar sin sesión ni CSRF solo `POST /api/soap/externo` y `GET /api/soap/externo.wsdl`:
  ```java
  if ((ruta.equals("/api/soap/externo") && req.getMethod().equals("POST"))
          || (ruta.equals("/api/soap/externo.wsdl") && req.getMethod().equals("GET"))) { chain.doFilter(req,res); return; }
  ```

- [ ] **Paso 1: Escribir `ExternoFiltroTest`** con `MockHttpServletRequest/Response` y un `FilterChain` falso que cuenta llamadas:
  - `sinClaveYClaveIncorrecta401ConFault`: ambas devuelven 401, `Content-Type` `text/xml`, cuerpo con `faultcode` `Client`, y la cadena **no** se invoca.
  - `claveCorrectaPasaALaCadena`.
  - `cuerpoSinLongitudOMayorDe2MiB413`: `Content-Length` ausente (−1) y `2 * 1024 * 1024 + 1` dan 413 sin invocar la cadena; justo `2 * 1024 * 1024` pasa.
  - `tercerLoteSimultaneoRecibe503`: con `permisos=2` y una cadena que bloquea con un `CountDownLatch`, dos hilos ocupan los permisos y un tercero recibe 503 con `Retry-After: 1` y `OCUPADO`, sin invocar su cadena.
  - `elPermisoSeLiberaSiLaCadenaFalla`: la cadena lanza `RuntimeException` dos veces seguidas con `permisos=2`; una tercera petición posterior pasa (no queda saturado).
  - `comparaLaClaveEnTiempoConstante`: una clave del mismo largo pero distinta, y una de largo distinto, dan 401 (sin excepciones).

- [ ] **Paso 2: Escribir `SeguridadFilterExternoTest`** (construye `new SeguridadFilter(json, false)` con un `JsonHttp` mínimo que se puede crear con un `JsonMapper` simple):
  - `postYWsdlDelExternoPasanSinSesion`: la cadena se invoca para `POST /api/soap/externo` y `GET /api/soap/externo.wsdl`.
  - `otrasRutasSoapSiguenDando404`: `POST /api/soap/otro` → 404 (comportamiento previo).
  - `clientesSinSesionSigueDando401` y `soloPostYGetAbrenLaRama`: `GET /api/soap/externo` → 404 y `POST /api/soap/externo.wsdl` → 404.

- [ ] **Paso 3: Ejecutar y ver el fallo.** `python3 scripts/test-externo.py --prueba 'ExternoFiltroTest,SeguridadFilterExternoTest'`. Esperado: FALLA.

- [ ] **Paso 4: Implementar `ExternoFiltro`, `ExternoConfig` y la rama en `SeguridadFilter`** como se fijó arriba. `MessageDigest.isEqual` sobre los bytes UTF-8 de ambas claves, igual que el token CSRF existente.

- [ ] **Paso 5: Ejecutar y ver que pasa.** Mismo comando. Esperado: verde. Después, regresión del filtro: `python3 scripts/test-externo.py --prueba 'Externo*Test,ValidacionExternoTest'`. Esperado: todo en verde.

---

### Tarea 6: Biblioteca JavaScript del sistema externo

**Archivos:**
- Crear: `frontend/public/assets/externo/soap.js`, `frontend/test/externo.test.mjs`

**Interfaces:**
- Produce (módulo ES, sin dependencias del DOM salvo `leerRespuesta`):
  - `export const NS = 'urn:naviwired:externo'`
  - `export function validarCampo(campo, valor) -> string` (cadena vacía si es válido; mensaje en español si no; mismas reglas y mismo `validacion.json` que Java)
  - `export function normalizarRegistro(r) -> {codigoExterno,nombre,apellido,correo,telefono}` (recorta, correo en minúsculas, teléfono vacío si falta)
  - `export function generarRegistro(n) -> registro` (n ≥ 1, determinista: `codigoExterno` `EXT-` + n con 6 dígitos mínimo, `correo` `usuario` + n con 6 dígitos + `@externo.test`, nombres y apellidos de listas fijas, teléfono `09` + 8 dígitos derivados de n)
  - `export function sobreRegistrar(sistema, registros) -> string` y `export function sobreConsultar(sistema, {codigoExterno, correo}) -> string` (escapan `& < > " '`; `registros` ya normalizados)
  - `export function leerRespuesta(xml, parser = new DOMParser()) -> {fault:{codigo,texto,codigoDetalle}} | {operacion:'Registrar',recibidos,insertados,duplicados,rechazados,rechazos:[{posicion,codigoExterno,motivo}]} | {operacion:'Consultar',total,registros:[…]}`
  - `export class Ocupado extends Error` (se lanza desde `enviarLote` cuando el servidor responde 503 `OCUPADO`; con propiedad `esperaMs`)
  - `export async function cargaMasiva({total, tamano, paralelo, enviarLote, esperar, alProgresar, estaPausado, senal, intentosMax = 6}) -> {insertados, duplicados, rechazados, lotes, reintentos}`: divide `1..total` en lotes de `tamano`, mantiene como máximo `paralelo` lotes en vuelo, llama `enviarLote(numeroDeLote, registros) -> Promise<{insertados,duplicados,rechazados}>`, reintenta con `esperar(ms)` y espera creciente (`min(250·2^intento, 4000)` ms, o `esperaMs` si viene) ante `Ocupado` o error de red, hasta `intentosMax`, no lanza nuevos lotes mientras `estaPausado()` sea verdadero, se detiene si `senal.aborted`, y llama `alProgresar({lotesHechos, lotesTotal, ...acumulados})` tras cada lote.

- [ ] **Paso 1: Escribir `frontend/test/externo.test.mjs`** con `node:test`:
  - `validarCampoCoincideConElFixtureDeJava`: recorre `../../backend/src/test/resources/externo/validacion.json` (expandiendo `repetir`) y afirma `validarCampo(...) === ''` si `valido`, no vacío si no.
  - `generarRegistroEsDeterminista`: `generarRegistro(1).codigoExterno === 'EXT-000001'`, `generarRegistro(200000).codigoExterno === 'EXT-200000'`, dos llamadas iguales, y los 200 000 códigos y correos son distintos (usa un `Set`), y cada registro generado pasa `validarCampo` en sus cinco campos.
  - `sobresEscapanXml`: `sobreRegistrar('SIM-FACT',[…nombre con & < > " ' 😀])` contiene `&amp;`, `&lt;`, `&gt;`, `&quot;`, `&apos;` y el emoji, y no contiene `<Co>` literal.
  - `cargaMasivaRespetaParaleloYLoteYTotal`: `total=200000, tamano=2000, paralelo=2` con un `enviarLote` falso: se llama 100 veces, nunca hay más de 2 en vuelo, la suma de insertados es 200000 y `alProgresar` se llama 100 veces.
  - `cargaMasivaReintentaAnteOcupado`: el primer intento de un lote lanza `Ocupado`; se reintenta tras `esperar`, y se cuenta en `reintentos` sin duplicar el lote.
  - `cargaMasivaSeDetieneAlAbortar`: abortar tras 3 lotes no lanza más y devuelve los parciales.
  - `cargaMasivaRespetaLaPausa`: con `estaPausado` verdadero no se inicia ningún lote hasta que cambia.
  - `agotarReintentosLanzaElError`.

- [ ] **Paso 2: Ejecutar y ver el fallo.** `node --test frontend/test/`. Esperado: FALLA (módulo inexistente).

- [ ] **Paso 3: Implementar `soap.js`** según las firmas. `leerRespuesta` usa `DOMParser` inyectable y `getElementsByTagNameNS`; no se prueba en Node (se comprueba en el navegador, Tarea 7).

- [ ] **Paso 4: Ejecutar y ver que pasa.** `node --test frontend/test/`. Esperado: todas en verde, incluida la de 200 000 registros únicos en menos de unos segundos.

---

### Tarea 7: Pantalla del sistema externo

**Archivos:**
- Crear: `frontend/public/assets/externo/index.html`, `externo.css`, `externo.js`

**Interfaces:**
- Consume: `soap.js` (Tarea 6), el servicio SOAP y el WSDL por el proxy del frontend (`/api/soap/externo`, `/api/soap/externo.wsdl`).
- Produce: la pantalla en `http://127.0.0.1:8086/assets/externo/index.html` (puerto del frontend de `scripts/local.py`).

Contenido de la pantalla (estructura, no código):
- Cabecera propia que deje claro que es otro sistema («Sistema externo simulado», sin la marca ni el escritorio de NAVI), con el estado de conexión.
- Paso 1: carga el WSDL con `fetch` y lista las operaciones y la dirección del servicio que contiene; si falla, lo dice y deshabilita el resto.
- Campo de clave `X-Api-Key` (tipo contraseña, solo en memoria, nunca en `localStorage`/`sessionStorage`) y selector de sistema (`SIM-FACT`, `SIM-SUCURSAL`).
- Formulario **Consultar** (código o correo) y formulario **Registrar un registro**, ambos con validación reactiva: `input` y `blur` validan cada campo con `validarCampo`, muestran el mensaje bajo el campo con `aria-invalid` y `aria-describedby`, y el botón se habilita cuando todo es válido.
- Panel **Carga masiva**: total por defecto 200 000, lote 2000, paralelo 2; botones Iniciar, Pausar/Reanudar y Cancelar; barra de progreso con `role="progressbar"`, velocidad (registros/s), insertados, duplicados, rechazados, reintentos; al terminar llama `Consultar` y muestra `total` frente a lo enviado.
- Bitácora de las últimas 50 llamadas con el sobre enviado y la respuesta (texto, nunca HTML).
- Todo con `<script type="module" src="./externo.js">` (la política CSP del frontend solo admite scripts del mismo origen) y estilos sin dependencias externas. Usa `textContent` y nunca `innerHTML` con datos recibidos.

- [ ] **Paso 1: Escribir los tres archivos** con la estructura anterior. `enviarLote` de la carga masiva hace `fetch('/api/soap/externo', {method:'POST', headers:{'Content-Type':'text/xml; charset=utf-8','SOAPAction':'"urn:naviwired:externo:Registrar"','X-Api-Key':clave}, body})`, lanza `Ocupado` si el estado es 503 o el Fault trae código `OCUPADO` (usando `Retry-After`), y convierte cualquier otro Fault en un `Error` con su `faultstring`.

- [ ] **Paso 2: Verificar el servido estático.** Arranca la pila con la base desechable y la clave de prueba (`NAVI_SOAP_KEY=clave-de-prueba python3 scripts/local.py`, en segundo plano), y comprueba con `curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8086/assets/externo/index.html` que da `200`, igual para `soap.js` y `externo.css`. Esperado: tres `200`. (No se toca `frontend/server.py`; la compilación de `build.py` incluye `public/` en su huella y se recompila sola.)

- [ ] **Paso 3: Verificar en un navegador real** con las herramientas de Playwright disponibles en la sesión: abre la página, comprueba que el WSDL se lista con `Consultar` y `Registrar`; escribe un correo `x` y confirma que aparece el mensaje de error al salir del campo y el botón está deshabilitado; con la clave correcta registra un registro válido y comprueba `insertados=1`; consulta ese mismo código; con una clave incorrecta confirma el mensaje del Fault 401. Guarda una captura en `/tmp/claude-1000/s/863061363369/scratchpad/externo.png` y revísala.

- [ ] **Paso 4: Carga masiva reducida.** En la misma página, con total 6000 (3 lotes), comprueba progreso, contadores y el total confirmado. Después deja la carga completa de 200 000 para la Tarea 8.

---

### Tarea 8: Verificación de extremo a extremo con 200 000 registros

**Archivos:**
- Crear: `scripts/verify-soap-masivo.py`, `docs/soap-externo.md`

**Interfaces:**
- Consume: `support.postgres/database/app/frontend/stop/free_port/run` y el JAR compilado.
- Produce: `python3 scripts/verify-soap-masivo.py` con salida `OK` por comprobación y un `docs/evidencias/soap-masivo-results.json` con tiempos y medidas.

El script hace, en este orden, con PostgreSQL desechable, `./mvnw --batch-mode -q -DskipTests package`, el JAR con `JAVA_TOOL_OPTIONS=-Xmx384m` (prueba que 200 000 caben con un heap pequeño), `NAVI_SOAP_KEY` fija, perfil académico (para que `GET /api/clientes` responda sin sesión desde loopback) y **todo el tráfico SOAP a través del proxy del frontend** (`support.frontend`), porque es el camino real y tiene el límite de 8 MiB:

- [ ] **Paso 1: Contrato y seguridad.**
  - `GET /api/soap/externo.wsdl` da 200, lista `Consultar` y `Registrar` y su `soap:address` apunta al servicio activo.
  - Sin clave y con clave incorrecta: 401 con `faultcode` `Client`.
  - Un cuerpo de 2 MiB + 1 y uno sin `Content-Length` (troceado, con `http.client`): 413.
  - `registros` vacío y un lote de **2001**: Fault `Client`, y a continuación un lote válido de 1 registro funciona (el servicio sigue vivo tras errores).
  - XML mal formado: error HTTP controlado, y el siguiente lote válido funciona.
  - El endpoint de cédula y `GET /api/clientes` siguen respondiendo igual (contrato intacto).

- [ ] **Paso 2: Carga de 200 000.** 100 lotes de 2000 (códigos `EXT-000001` a `EXT-200000`, correos únicos `@externo.test`) con `ThreadPoolExecutor(max_workers=2)`, reintentando con espera si llega 503. Mientras corre, un hilo monitor llama cada 200 ms a `/api/estado` y `/api/clientes` (por el frontend) y registra la latencia máxima y cualquier estado distinto de 200. Comprueba: `psql` da exactamente 200 000 filas en `registro_externo`; `Consultar` sin criterio devuelve `total=200000`; `GET /api/clientes` sigue devolviendo `[]` con `X-Total-Clientes: 0` (la tabla `cliente` no se tocó); latencia máxima de `/api/estado` por debajo de 2 s y ningún estado distinto de 200 en el monitor; el proceso Java no se reinició (mismo PID) y su `VmHWM` en `/proc/<pid>/status` queda por debajo de 1 GiB.

- [ ] **Paso 3: Idempotencia.** Reenvía los 100 lotes: la suma de `insertados` es 0 y la de `duplicados` es 200 000; el conteo en BD sigue en 200 000.

- [ ] **Paso 4: Saturación controlada.** Lanza 8 lotes grandes a la vez directamente al backend: al menos uno responde 503 con `Retry-After: 1` y `OCUPADO`, los demás 200, todos los códigos son 200 o 503 (ninguno 500), y justo después un lote normal responde 200 y `/api/estado` responde 200.

- [ ] **Paso 5: Persistencia y semilla.** Tras reiniciar el JAR, `Consultar` sigue dando 200 000 y `sistema_externo` tiene exactamente 2 filas (la semilla no se duplica al arrancar de nuevo).

- [ ] **Paso 6: Ejecutar y registrar.** `python3 scripts/verify-soap-masivo.py`. Esperado: termina con código 0; copia el tiempo total, el pico de memoria y la latencia máxima a `docs/evidencias/soap-masivo-results.json`. Si el heap de 384 MB no alcanza, no subas el límite sin investigar: reduce el tamaño de lote o revisa la causa, y anótalo en el resultado.

- [ ] **Paso 7: Escribir `docs/soap-externo.md`** (breve): cómo arrancar (`NAVI_SOAP_KEY=… python3 scripts/local.py`), dónde está la clave si no se define (log del backend en `.runtime/`), la URL de la pantalla, un ejemplo de sobre `Registrar`/`Consultar`, los límites y los códigos de error, y cómo repetir la verificación.

---

### Tarea 9: Declaración de uso de IA

**Archivos:**
- Crear: `IA.md`

**Contenido (todo en español, primera persona del estudiante donde corresponda a su responsabilidad; solo hechos comprobables en el repositorio):**
- Herramienta y modelo: Claude Code (Anthropic) con Claude Sonnet 5.5, ejecutado en el entorno del estudiante; qué hizo en esta ampliación (diseño, módulo SOAP, esquema, pantalla externa, pruebas, scripts de verificación y este documento) y cómo se condujo (revisión de lo existente, diseño aprobado por el estudiante antes de escribir código, desarrollo guiado por pruebas).
- Alcance: lista de archivos y carpetas creados en esta ampliación y la única modificación a código existente (`SeguridadFilter`), tomadas de `git status`/`git diff`.
- Uso de IA en el producto: el chat con proveedor de reglas y la opción Ollama local ya documentados en `docs/arquitectura.md`; el fondo visual generado con una herramienta de imágenes según `docs/diseno-copland.md`. Se cita el documento de origen de cada afirmación.
- Cómo se verificó: pruebas JUnit, `node --test`, `scripts/verify-soap-masivo.py` y las suites existentes, con el resultado real de la ejecución final (no se inventan cifras).
- Responsabilidad y límites: el estudiante revisó, ejecutó y debe poder explicar el código; la IA puede cometer errores; no se incluyeron secretos ni datos personales reales (los 200 000 registros son sintéticos); lo que el repositorio no permite comprobar (por ejemplo, cuánto del trabajo anterior hizo la IA y cuánto el estudiante) queda dicho como tal y se deja al estudiante completarlo, sin afirmarlo.

- [ ] **Paso 1: Reunir los hechos.** Ejecuta `git status --short` y `git diff --stat` para la lista real de archivos; copia las cifras de la ejecución final de la Tarea 10.
- [ ] **Paso 2: Escribir `IA.md`** con el contenido anterior.
- [ ] **Paso 3: Verificar.** Cada ruta citada en `IA.md` existe (`for f in $(grep -o '`[^`]*\.[a-z]*`' IA.md | tr -d '`'); do ...`) y cada cifra coincide con `docs/evidencias/soap-masivo-results.json` y con la salida de Maven. Esperado: ninguna ruta inexistente.

---

### Tarea 10: Regresión completa y comprobación de alcance

- [ ] **Paso 1: Suite principal.** `python3 scripts/verify.py`. Esperado: termina con código 0 (JUnit completo incluyendo las pruebas nuevas, y las 101 comprobaciones HTTP). Si falla algo que no es nuevo, investiga con `superpowers:systematic-debugging` antes de tocar nada.
- [ ] **Paso 2: Resto de suites.** `python3 scripts/verify-queries.py`, `python3 scripts/verify-benchmark.py`, `python3 scripts/verify-reactions.py`. Esperado: código 0 en todas. (`verify-social.py` necesita ffmpeg/Chromium: ejecútala si el entorno lo permite y di si no.)
- [ ] **Paso 3: Frontend.** `node --test frontend/test/` y `python3 frontend/build.py`. Esperado: verde y compilación sin errores; confirma que `frontend/dist/assets/externo/index.html` existe.
- [ ] **Paso 4: Alcance.** `git status --short` y `git diff --stat`. Esperado: solo archivos nuevos y la modificación a `SeguridadFilter.java` (más `README.md`, que ya venía modificado y no se tocó). Cualquier otra modificación se revierte o se explica.
- [ ] **Paso 5: Informe final** con cifras reales: pruebas JUnit y de Node, comprobaciones HTTP, tiempo de los 200 000, pico de memoria, latencia máxima del monitor, y lo que no se pudo ejecutar.

---

## Autorrevisión (hecha al escribir el plan)

- **Cobertura del spec:** contrato WSDL y operaciones (T4); lotes de 2000, ON CONFLICT, conteos (T3); filtro con clave, 2 MiB y semáforo de 2 (T5); apertura en `SeguridadFilter` (T5); tablas, FK, UNIQUE, CHECK y semilla (T1); validación en tres capas con un único fixture (T1, T2, T6, T7); pantalla externa con WSDL, formularios, carga masiva y bitácora (T6, T7); verificación con 200 000, heap reducido, monitor de la API y suites actuales (T8, T10); `IA.md` (T9). `docs/soap-externo.md` no estaba en el spec: es la guía mínima para ejecutar lo anterior.
- **Desviación del spec:** la pantalla se sirve en `/assets/externo/index.html` y no en `/externo/` porque `server.py` solo sirve `/assets/*`; el spec ya lo recoge.
- **Consistencia de tipos:** `RegistroExterno`, `RegistroExternoRequest`, `LoteResponse`, `ConsultaResponse`, `ExternoRepository.insertarLote` y las constantes de `ExternoService` se definen en las tareas 2 y 3 y se usan sin cambios en las 4, 5 y 8.
