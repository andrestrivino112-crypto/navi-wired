# Sistema externo por SOAP

NAVI publica un contrato WSDL con dos operaciones, `Consultar` y `Registrar`, para que otro sistema registre y consulte clientes. El sistema externo está simulado por una aplicación aparte ([`simulador/`](../simulador)) con su propio servidor. El servicio está pensado para recibir **200 000 registros** sin colapsar: los datos llegan en lotes de hasta 2 000 y NAVI procesa solo 2 lotes a la vez.

## Cómo probarlo

1. Elige una clave y arranca NAVI con ella. Si no defines `NAVI_SOAP_KEY`, el backend genera una al arrancar y la imprime una vez en la terminal donde ejecutaste `local.py`, en la línea `Clave SOAP del sistema externo (generada): …`.

   ```bash
   NAVI_SOAP_KEY=clave-local-de-prueba python3 scripts/local.py
   ```

2. Abre la pantalla del sistema externo: **http://127.0.0.1:8088**. Es una página independiente: no usa el escritorio ni la sesión de NAVI.
3. Escribe la clave. La pantalla lee el WSDL, valida cada campo mientras escribes y permite consultar, registrar uno o lanzar la **carga masiva** (200 000 por defecto, en 100 lotes de 2 000, con 2 en paralelo). Mientras dura, el escritorio de NAVI sigue respondiendo.

## Contrato

- WSDL: `GET /api/soap/externo.wsdl` (público). Servicio: `POST /api/soap/externo`. Espacio de nombres `urn:naviwired:externo`, SOAP 1.1 document/literal.
- Toda llamada lleva la cabecera `X-Api-Key` y un `Content-Length` conocido de como máximo 2 MiB.
- Sistemas sembrados: `SIM-FACT`, `SIM-SUCURSAL`, `SIM-TIENDA` y `SIM-BANCO`. Un cliente externo se identifica por `(sistema, codigoExterno)`: reenviarlo no lo duplica.

`Registrar` (1 a 2 000 registros por mensaje):

```xml
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
  <Registrar xmlns="urn:naviwired:externo">
    <sistema>SIM-FACT</sistema>
    <registro>
      <codigoExterno>EXT-000001</codigoExterno><nombre>Ana</nombre><apellido>Paz</apellido>
      <correo>ana@externo.test</correo><telefono>0991112233</telefono>
    </registro>
  </Registrar>
</s:Body></s:Envelope>
```

La respuesta cuenta `recibidos`, `insertados`, `duplicados` y `rechazados` (siempre suman lo recibido) y trae hasta 20 `rechazo` con `posicion`, `codigoExterno` y `motivo` (un correo que ya es de otro cliente). Si algún registro es inválido, la respuesta es un SOAP Fault que dice cuál y **no se guarda ninguno** del mensaje.

`Consultar`: con `sistema` devuelve el `total` de clientes de ese sistema; con `codigoExterno` (dentro del sistema) o `correo` (en todo NAVI) devuelve además hasta 20 coincidencias con su origen.

```bash
curl -s http://127.0.0.1:8086/api/soap/externo -H 'Content-Type: text/xml' -H 'X-Api-Key: clave-local-de-prueba' \
  --data '<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><Consultar xmlns="urn:naviwired:externo"><sistema>SIM-FACT</sistema></Consultar></s:Body></s:Envelope>'
```

## Arquitectura: tres capas y SOLID

El paquete `externo/` es solo un adaptador SOAP. El negocio y los datos viven en `cliente/`, los mismos que usa el CRUD. Cada capa solo habla con la de abajo.

```
POST /api/soap/externo                                   GET/POST/PUT/DELETE /api/clientes
  │  SeguridadFilter → ClaveFiltro → TamanoFiltro → ConcurrenciaFiltro
  ▼                                                        ▼
PRESENTACIÓN   externo/soap/ExternoEndpoint ── ExternoXml      cliente/controller/ClienteServlet
  ▼  ClienteService  (interfaz)
NEGOCIO        cliente/service/ClienteServiceImpl ── ClasificadorLote ── ValidadorCliente
  ▼  ClienteRepository · ClienteExternoRepository · OrigenRepository  (interfaces)
DATOS          cliente/repository/Jdbc* ──► PostgreSQL (tablas cliente y origen)
```

| Principio | Cómo se cumple |
| --- | --- |
| **S**: una sola razón de cambio | Cada filtro hace un control; `ExternoXml` solo traduce XML; `ClasificadorLote` solo clasifica; `ValidadorClienteImpl` solo valida |
| **O**: abierto a extender | Un control de entrada nuevo es un filtro más registrado en `ExternoConfig`; una regla nueva de un campo es una anotación en `ClienteRequest` |
| **L**: sustitución | Las pruebas reemplazan los repositorios por implementaciones en memoria (`FakesCliente`) sin cambiar el servicio |
| **I**: interfaces pequeñas | Las lecturas paginadas (`ConsultaClientesService`), la inserción masiva (`ClienteExternoRepository`) y el catálogo (`OrigenRepository`) tienen su propia interfaz |
| **D**: depender de abstracciones | El Servlet y el endpoint conocen `ClienteService`; el servicio recibe interfaces de repositorio y de validador por constructor |

La regla de capas se comprueba con una prueba que lee los `import` del código:

```bash
python3 scripts/test-externo.py --prueba ArquitecturaTest
```

## Reglas de cada registro

Las mismas en la pantalla externa, en el servicio Java (anotaciones de `ClienteRequest`) y en los CHECK de PostgreSQL (`schema.sql`):

| Campo | Regla |
| --- | --- |
| `codigoExterno` | Obligatorio, 1 a 40 caracteres de `A-Z a-z 0-9 . _ -` |
| `nombre`, `apellido` | Obligatorios, hasta 80 caracteres |
| `correo` | Obligatorio, hasta 120, formato `nombre@dominio.ext`; se guarda en minúsculas |
| `telefono` | Opcional, hasta 20, números con extensión opcional `ext` o `x` |

## Errores

| Situación | HTTP | Respuesta |
| --- | --- | --- |
| Falta la clave o es incorrecta | 401 | SOAP Fault `Client` |
| Cuerpo de más de 2 MiB o sin `Content-Length` | 413 | SOAP Fault `Client` |
| Sistema desconocido, lote vacío o de más de 2 000, o algún registro inválido | 500 | SOAP Fault `Client` con el motivo |
| NAVI ya procesa 2 lotes | 503 | SOAP Fault `Server`, detalle `OCUPADO` y `Retry-After: 1`. Se reintenta el mismo lote |

## Datos

Los clientes externos se guardan en la tabla `cliente`, igual que los de NAVI, y aparecen en Contactos. `cliente.origen_id` apunta al catálogo `origen`. Las tablas se crean al arrancar; sobre una base de una versión anterior, `schema.sql` añade las columnas que faltan sin borrar filas.

## Repetir la verificación

```bash
python3 scripts/test-externo.py          # pruebas Java con un PostgreSQL temporal
node --test simulador/test/soap.test.mjs # pruebas de la biblioteca del sistema externo
python3 scripts/verify-soap-masivo.py    # 200 000 registros contra el JAR real con heap de 384 MB
```

El último script comprueba el conteo exacto en PostgreSQL, el reenvío sin duplicados, que `/api/estado` y `/api/clientes` respondan durante la carga, la saturación con 503 controlados y el reinicio. Guarda las medidas en `docs/evidencias/soap-masivo-results.json`.
