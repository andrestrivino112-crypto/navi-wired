# DTO, mappers y consultas paginadas

React continúa en `frontend/` y Spring Boot en `backend/`. El cambio añade MyBatis Spring Boot Starter **4.1.0** para las lecturas dinámicas de Contactos, Muro y Personas. Las etiquetas `<choose>`, `<when>`, `<otherwise>`, `<if>` y `<where>` pertenecen al SQL dinámico de MyBatis; no se incorporan JSP ni JSTL. Referencias oficiales: [SQL dinámico](https://mybatis.org/mybatis-3/dynamic-sql.html), [parámetros y ResultMap](https://mybatis.org/mybatis-3/sqlmap-xml.html), [versión del starter](https://github.com/mybatis/spring-boot-starter/releases/tag/mybatis-spring-boot-4.1.0).

## Organización

Las rutas Java son relativas a `backend/src/main/java/ec/edu/naviwired/`:

```text
cliente/
  dto/request/      ClienteRequest, ClienteConsultaRequest
  dto/response/     ClienteResponse
  mapper/           ClienteDtoMapper, ClienteConsultaMapper
  service/          ClienteService, ConsultaClientesService
publicacion/
  dto/request/      PublicacionRequest, ReaccionRequest, PublicacionConsultaRequest
  dto/response/     PublicacionResponse
  mapper/           PublicacionDtoMapper, PublicacionConsultaMapper
social/
  dto/request/      SolicitudAmistadRequest, EstadoAmistadRequest,
                    MensajeDirectoRequest, LecturaRequest, PersonaConsultaRequest
  dto/response/     PersonaResponse, AmistadResponse, MensajeDirectoResponse,
                    ConversacionResponse
  mapper/           SocialDtoMapper, PersonaConsultaMapper
chat/
  dto/request/      MensajeRequest
  dto/response/     MensajeResponse, ChatResponse
  mapper/           MensajeDtoMapper
seguridad/
  dto/request/      CredencialesRequest, PerfilRequest, PreferenciasRequest
  dto/response/     UsuarioResponse, SesionResponse, PreferenciasResponse
  model/            Usuario y Preferencias internos
shared/
  dto/request/      PaginacionRequest
  dto/response/     PaginaResponse, ApiError, EstadoResponse
  http/             ParametrosConsulta, PaginacionHttp, JsonHttp
  mybatis/          InstantStringTypeHandler
```

Los modelos internos no se serializan directamente desde los servlets de Clientes, Publicaciones, Chat o Social: los mappers DTO construyen respuestas explícitas. Las credenciales se reciben únicamente en Request; `UsuarioResponse` no contiene el hash. Los archivos de perfil y chat mantienen su transporte binario y devuelven los DTO de usuario/mensaje correspondientes; no se inventan cuerpos JSON para subir imágenes o voz.

Los mappers SQL son interfaces `@Mapper`; los XML están en `backend/src/main/resources/mappers/{cliente,publicacion,social}/`. El mapper DTO transforma objetos Java; el mapper MyBatis ejecuta SQL y mapea filas. Son responsabilidades distintas. No se usa JPA.

## Parámetros comunes

| Parámetro | Contrato |
| --- | --- |
| `pagina` | Base 1; entero entre 1 y 1 000 000. Cambiar filtros reinicia a 1 en React. |
| `tamano` | Entre 1 y 100; la interfaz ofrece tamaños más pequeños. |
| `buscar` | Texto literal, sin comodines SQL. Hasta 120 caracteres en contactos/muro; alias de 2–32 caracteres en personas, con @ inicial opcional. Vacío permite listar. |
| `direccion` | `asc` o `desc`. |
| `orden` | Una opción permitida por el recurso; nunca un fragmento SQL libre. |

Los parámetros repetidos se rechazan con 400. Los parámetros de página negativos, desbordados o fuera de límites, campos de filtro desconocidos y direcciones/órdenes no admitidos también producen 400 con `ApiError(mensaje)`.

## Clientes

```http
GET /api/clientes?pagina=1&tamano=20&buscar=maria&campo=nombre&orden=apellido&direccion=asc&origen=SIM-TIENDA
```

`campo`: `todos`, `nombre`, `apellido`, `correo` o `telefono`. `orden`: `id`, `nombre`, `apellido` o `correo`. `origen` (opcional): código del catálogo, que se consulta en `GET /api/clientes/origenes`. Por defecto: campo todos, orden id ascendente y tamaño 20. El XML elige la columna de búsqueda con `<choose>/<when>/<otherwise>`, aplica `strpos` con un valor enlazado, ordena de forma estable y ejecuta `LIMIT`/`OFFSET` en PostgreSQL.

**Compatibilidad académica:** `GET /api/clientes` sin estos parámetros devuelve un array con hasta 1 000 clientes y el total en `X-Total-Clientes`, usando el repositorio JDBC; si hay más, añade `X-Lista-Truncada`. Si se envía un filtro o parámetro de página se utiliza el mapper paginado. React envía siempre parámetros y ya no filtra una lista completa en memoria. POST/PUT/DELETE conservan sus rutas, validaciones, `PreparedStatement`, estados y cuerpos.

## Muro

```http
GET /api/publicaciones?pagina=2&tamano=10&buscar=java&orden=likes&direccion=desc&reaccion=like
```

Opcionales: `autorId` positivo; `reaccion=todas|like|dislike|sin-reaccion`; `orden=id|likes|dislikes`. Predeterminado: id descendente, tamaño 10. La reacción filtrada pertenece al lector de la sesión, nunca a otro usuario enviado por el cliente. Los totales like/dislike siguen incluyendo todos los votos. El orden incorpora el id como desempate.

Sin parámetros se conserva la lista histórica de hasta 50 publicaciones. Con parámetros se pagina todo el conjunto coincidente. El `ResultMap` declara el constructor y usa `InstantStringTypeHandler` para conservar exactamente los timestamps ISO de las respuestas JDBC. Cambiar una reacción actualiza el elemento y vuelve a consultar los filtros/contadores vigentes.

## Personas

```http
GET /api/usuarios?pagina=2&tamano=12&buscar=akira&orden=alias&direccion=asc
```

`orden=alias|id`; predeterminados alias ascendente y tamaño 12. El SQL excluye a la propia cuenta antes de contar/paginar. No devuelve correo ni hash. React permite navegar a las cuentas posteriores a las primeras doce.

Se conserva el comportamiento anterior sin parámetros de paginación/orden: hasta 12 coincidencias, incluyendo la búsqueda `?buscar=…`. Las amistades completas siguen alimentando solicitudes, estados y contadores de Chats; no se truncan silenciosamente. Los mensajes directos ya se paginan en SQL con cursor `antes` y bloques de 50. Echo conserva la ventana propia de 80 mensajes para su contexto.

## Respuestas y metadatos

El JSON de las colecciones continúa siendo un array para mantener los clientes existentes. `PaginaResponse<T>` agrupa internamente elementos y metadatos; el servlet transforma sus elementos a DTO Response y publica:

```http
X-Total-Resultados: 75
X-Pagina: 1
X-Tamano-Pagina: 20
X-Total-Paginas: 4
X-Hay-Siguiente: true
```

En Clientes también se devuelve `X-Total-Clientes` con el total coincidente, no el tamaño de la página. El total se obtiene con `COUNT(*)` y el mismo filtro. Las dos lecturas se ejecutan en una transacción de solo lectura con aislamiento `REPEATABLE_READ`, para que el conteo y los elementos usen la misma instantánea. Una página fuera del rango devuelve array vacío con su total; React vuelve a la última página válida después de un borrado. Sin coincidencias, el total de páginas HTTP es 0 y el control muestra página 1 de 1, con los botones desactivados.

## SQL seguro

Ejemplo real del mapper de Clientes:

```xml
<choose>
  <when test="consulta.campo == 'nombre'">
    strpos(lower(nombre),#{consulta.buscar}) &gt; 0
  </when>
  <otherwise>
    strpos(lower(concat_ws(' ',nombre,apellido,correo,telefono)),#{consulta.buscar}) &gt; 0
  </otherwise>
</choose>
LIMIT #{consulta.paginacion.tamano} OFFSET #{consulta.paginacion.desplazamiento}
```

Todos los valores se enlazan con `#{…}` como parámetros de `PreparedStatement`. Los nombres de columna y ASC/DESC proceden exclusivamente de ramas SQL fijas con opciones validadas; no hay sustitución `${…}` ni concatenación de entradas del usuario. `%` y `_` se buscan literalmente mediante `strpos`. Los SELECT tienen timeout de 10 segundos. Las rutas exigen la misma sesión y CSRF de antes; los filtros no otorgan acceso a datos privados.

## Frontend y verificación

`usePagedCollection` centraliza metadatos, tamaño/página, cancelación de peticiones anteriores, actualización tras escrituras y corrección de páginas vacías. `useDebouncedValue` limita las consultas al escribir. `Pagination.jsx` ofrece Anterior/Siguiente y selección de tamaño con el estilo Copland y controles táctiles. Las búsquedas y órdenes se envían a SQL.

```bash
python3 scripts/verify.py
python3 scripts/verify-queries.py
PLAYWRIGHT_MODULE="$PWD/.runtime/browser-tools/node_modules/playwright" python3 scripts/visual.py --queries-only
```

Se necesita preparar Playwright según el README para el tercer comando. Todas estas pruebas usan PostgreSQL desechable. `queries-results.json` comprueba parámetros, intentos de inyección, campos, metadatos, aislamiento y equivalencia de los DTO; `query-browser-results.json` comprueba varias páginas, cambio de filtros, borrados y viewports de 390/320 px. Los fixtures no se crean en la base personal.
