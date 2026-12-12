# Cómo demostrar el SOAP (paso a paso corto)

Hay **dos aplicaciones**, cada una con su puerto:

| Qué | URL |
|---|---|
| NAVI WIRED (front principal) | http://127.0.0.1:8086 |
| Sistema externo simulado «Facturación remota» (otra app, su propio servidor) | http://127.0.0.1:8088 |
| WSDL que publica NAVI | http://127.0.0.1:8087/api/soap/externo.wsdl |

Arranque (una sola terminal, déjala abierta):

```bash
NAVI_SOAP_KEY=clave-de-revision python3 scripts/local.py
```

## Demostración en 5 pasos

La única clave que hay que escribir es **`clave-de-revision`** (en el sistema externo).

1. Abre **http://127.0.0.1:8088**. Arriba debe decir *Contrato WSDL: leído correctamente* y las operaciones **Consultar, Registrar**.
2. En **Clave del sistema externo** escribe `clave-de-revision`. En **Sistema que envía los datos** elige **SIM-TIENDA**.
3. **Registrar un registro:** código `TIE-1`, correo `ana@tienda.test`, nombre y apellido cualquiera → **Registrar en NAVI**. Debe decir *«TIE-1 guardado en NAVI»*.
4. **Consultar:** escribe el código `TIE-1` → **Consultar**. Devuelve el cliente real.
5. Abre **NAVI (http://127.0.0.1:8086) → Contactos** (con tu cuenta). Aparece el cliente con **Origen = Tienda en línea simulada · TIE-1**. Prueba el filtro **Origen**.

Si no tienes cuenta en NAVI: *Crear cuenta*, cualquier alias/correo/contraseña (8+), cédula de prueba `0100000009` → *Verificar cédula* → responde la suma.

## SOAP Fault (dato inválido)

En *Registrar un registro* marca **Enviar sin validar**, pon el correo `abc` y envía. NAVI responde con un **SOAP Fault (Client)** que dice qué registro y qué campo fallaron, y **no guarda nada**.

## 200 000 datos sin que el sistema se caiga

En *Carga masiva* (sistema **SIM-TIENDA**, que está vacío) deja `200000` / `2000` / `2` → **Iniciar carga**. Mientras corre, abre Contactos en otra pestaña: NAVI sigue respondiendo. Al terminar dice cuántos insertó. Si pulsas **Iniciar carga** otra vez: `insertados 0, duplicados 200000` (reenviar es seguro).

> La pantalla genera los mismos correos para cualquier sistema y el correo es único en NAVI: haz la carga en un solo sistema. Si la repites en otro, los rechaza.

## Ver los datos en DBeaver

Conexión PostgreSQL: host `127.0.0.1`, puerto `55439`, base `navi_wired`, usuario `navi`. Contraseña:

```bash
python3 -c "import json; print(json.load(open('.runtime/postgres/connection.json'))['password'])"
```

Tablas: `cliente` (los datos) y `origen` (catálogo, relacionada por `cliente.origen_id`). Los clientes SOAP y los de NAVI están **en la misma tabla**; `origen` dice de dónde vino cada uno.

```sql
-- Los últimos clientes con su origen (JOIN con la tabla relacionada)
SELECT c.id, o.codigo AS origen, c.codigo_externo, c.nombre, c.apellido, c.correo
FROM cliente c JOIN origen o ON o.id = c.origen_id
ORDER BY c.id DESC LIMIT 20;

-- Cuántos hay por origen
SELECT o.codigo, o.tipo, count(c.id) AS clientes
FROM origen o LEFT JOIN cliente c ON c.origen_id = o.id
GROUP BY o.codigo, o.tipo ORDER BY o.codigo;

-- El que registraste a mano
SELECT * FROM cliente WHERE codigo_externo = 'TIE-1';

-- Nada repetido por (origen, código): debe dar 0 filas
SELECT origen_id, codigo_externo, count(*) FROM cliente
WHERE codigo_externo IS NOT NULL GROUP BY 1, 2 HAVING count(*) > 1;
```

Después de una carga pulsa **F5** en DBeaver para refrescar. El diagrama de la relación está en **Properties → ER Diagram** de `cliente`.

## Para las preguntas

- **¿Por qué SOAP y no REST?** El sistema externo es otro programa que necesita un **contrato formal** (el WSDL) que los dos leen. REST sirve para el front propio de NAVI; SOAP, para integrar dos sistemas por contrato.
- **¿Qué reglas se aplican?** Las mismas que en REST: el SOAP llama al **mismo `ClienteService`**. Hay tres barreras: Bean Validation → reglas del Service → `UNIQUE`/`CHECK` de PostgreSQL.
- **El WSDL en una frase por parte:** `types` = los datos (XSD) · `message` = lo que viaja en cada llamada · `portType` = las operaciones (Consultar, Registrar) · `binding` = cómo viajan (SOAP sobre HTTP) · `service` = la dirección donde está.
- **¿Dónde está el código?** Endpoint: `backend/.../externo/soap/ExternoEndpoint.java` · Service: `cliente/service/ClienteServiceImpl.java` · WSDL: `backend/src/main/resources/wsdl/externo.wsdl` · Simulador: carpeta `simulador/`.
