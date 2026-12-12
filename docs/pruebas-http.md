# Peticiones reproducibles

Ejecuta los ejemplos de Cliente con el perfil académico, vinculado a localhost, sobre una base nueva y sin datos de demostración. Con el ejecutor: `NAVI_SEMILLA=ninguna python3 scripts/local.py --academico`. El modo normal exige cookies de sesión y `X-CSRF-Token`. No vacíes una base existente para reproducir la primera prueba.

La opción automatizada y aislada es `python3 scripts/verify.py`: crea bases `navi_junit`, `navi_academico` y `navi_normal` dentro de su propio PostgreSQL temporal, ejecuta `./mvnw clean verify`, arranca procesos reales y los reinicia. Guarda resultados sin cookies ni tokens en `docs/evidencias/`. Sus bases temporales se eliminan al terminar; no comparte las de desarrollo.

## CRUD académico con curl

```bash
BASE=http://127.0.0.1:8086
curl -i "$BASE/api/clientes"
# 200, [], X-Total-Clientes: 0 en una base nueva

MARIA=$(curl -sS -X POST "$BASE/api/clientes" -H 'Content-Type: application/json' \
  -d '{"nombre":"María","apellido":"Pérez","correo":"Maria@Mail.com","telefono":"0991112233"}')
MARIA_ID=$(printf '%s' "$MARIA" | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')
printf '%s\n' "$MARIA"

CARLOS=$(curl -sS -X POST "$BASE/api/clientes" -H 'Content-Type: application/json' \
  -d '{"nombre":"Carlos","apellido":"Loor","correo":"carlos@mail.com"}')
CARLOS_ID=$(printf '%s' "$CARLOS" | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')
printf '%s\n' "$CARLOS"

curl -i "$BASE/api/clientes"
curl -i "$BASE/api/clientes/$MARIA_ID"
curl -i -X PUT "$BASE/api/clientes/$MARIA_ID" -H 'Content-Type: application/json' \
  -d '{"nombre":"María José","apellido":"Pérez","correo":"maria@mail.com","telefono":"0987654321"}'
curl -i -X DELETE "$BASE/api/clientes/$CARLOS_ID"
curl -i "$BASE/api/clientes/$CARLOS_ID"
# Detener y volver a iniciar la app conservando la base, después:
curl -i "$BASE/api/clientes/$MARIA_ID"
```

Para ver también las cabeceras de creación, agrega `-i` a peticiones separadas; las variables anteriores guardan únicamente el JSON para extraer el id real.

## Casos de error

```bash
# 409: correo de María ya registrado
curl -i -X POST "$BASE/api/clientes" -H 'Content-Type: application/json' \
  -d '{"nombre":"Otra","apellido":"Persona","correo":"maria@mail.com"}'
# 400: obligatorio
curl -i -X POST "$BASE/api/clientes" -H 'Content-Type: application/json' \
  -d '{"apellido":"Pérez","correo":"otro@mail.com"}'
# 400: formato de correo
curl -i -X POST "$BASE/api/clientes" -H 'Content-Type: application/json' \
  -d '{"nombre":"A","apellido":"B","correo":"sinarroba"}'
# 400: JSON mal formado
curl -i -X POST "$BASE/api/clientes" -H 'Content-Type: application/json' -d '{"nombre":'
# 415: texto plano
curl -i -X POST "$BASE/api/clientes" -H 'Content-Type: text/plain' -d 'texto'
# 405: POST con id
curl -i -X POST "$BASE/api/clientes/$MARIA_ID" -H 'Content-Type: application/json' -d '{}'
# 400: id no numérico
curl -i "$BASE/api/clientes/abc"
# 404: id inexistente (se usa un número fuera de los ids del conjunto de prueba)
curl -i "$BASE/api/clientes/9223372036854775807"
curl -i -X PUT "$BASE/api/clientes/9223372036854775807" -H 'Content-Type: application/json' \
  -d '{"nombre":"A","apellido":"B","correo":"a@b.co"}'
# Crear explícitamente un nuevo contacto antes del caso 18
curl -i -X POST "$BASE/api/clientes" -H 'Content-Type: application/json' \
  -d '{"nombre":"Carlos","apellido":"Loor","correo":"carlos@mail.com"}'
curl -i -X PUT "$BASE/api/clientes/$MARIA_ID" -H 'Content-Type: application/json' \
  -d '{"nombre":"María","apellido":"Pérez","correo":"carlos@mail.com"}'
# 400: PUT sin id
curl -i -X PUT "$BASE/api/clientes" -H 'Content-Type: application/json' -d '{}'
# 404: DELETE inexistente; 400: DELETE sin id
curl -i -X DELETE "$BASE/api/clientes/9223372036854775807"
curl -i -X DELETE "$BASE/api/clientes"
```

Todos los errores anteriores son objetos JSON con `mensaje`; los de validación añaden `errores`, con un mensaje por campo. El 500 se comprueba apagando únicamente el PostgreSQL temporal del ejecutor, nunca el servicio del sistema. El detalle de esa falla queda en `academico.log`.

## Sesión, CSRF, muro y chat con curl

Vuelve al modo normal antes de esta parte. Usa un directorio temporal para las cookies, que no se debe compartir. La cuenta de ejemplo se registra explícitamente al ejecutar estos comandos; no existe precargada.

```bash
BASE=http://127.0.0.1:8086
PRUEBA_NAVI=$(mktemp -d)
curl -sS -c "$PRUEBA_NAVI/cookies" "$BASE/api/auth/sesion" > "$PRUEBA_NAVI/sesion.json"
CSRF=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["csrf"])' "$PRUEBA_NAVI/sesion.json")

# Número construido para el taller, con provincia 01 y dígito verificador 9.
curl -fsS -b "$PRUEBA_NAVI/cookies" "$BASE/api/soap/cedula" \
  -H 'Content-Type: text/xml; charset=utf-8' -H "X-CSRF-Token: $CSRF" \
  -H 'SOAPAction: "urn:naviwired:cedula:ValidarCedula"' \
  --data-binary '<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
    <ValidarCedula xmlns="urn:naviwired:cedula"><numero>0100000009</numero></ValidarCedula>
  </s:Body></s:Envelope>' > "$PRUEBA_NAVI/reto.xml"
RETO_ID=$(python3 -c 'import sys,xml.etree.ElementTree as E; print(E.parse(sys.argv[1]).findtext(".//{urn:naviwired:cedula}retoId"))' "$PRUEBA_NAVI/reto.xml")
python3 -c 'import sys,xml.etree.ElementTree as E; print(E.parse(sys.argv[1]).findtext(".//{urn:naviwired:cedula}pregunta"))' "$PRUEBA_NAVI/reto.xml"
read -r -p 'Tu respuesta numérica: ' RESPUESTA

# Elige tus propios valores y una contraseña que no reutilices.
curl -sS -b "$PRUEBA_NAVI/cookies" -c "$PRUEBA_NAVI/cookies" -X POST "$BASE/api/auth/registro" \
  -H 'Content-Type: application/json' -H "X-CSRF-Token: $CSRF" \
  -d "{\"alias\":\"mi_alias\",\"correo\":\"mi_alias@example.org\",\"password\":\"Cambiar-esta-clave-2026\",\"retoId\":\"$RETO_ID\",\"respuesta\":\"$RESPUESTA\"}" \
  > "$PRUEBA_NAVI/entrada.json"
CSRF=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["csrf"])' "$PRUEBA_NAVI/entrada.json")

curl -i -b "$PRUEBA_NAVI/cookies" "$BASE/api/clientes"
curl -i -b "$PRUEBA_NAVI/cookies" -X POST "$BASE/api/publicaciones" \
  -H 'Content-Type: application/json' -H "X-CSRF-Token: $CSRF" -d '{"contenido":"Mi primera señal."}'
curl -i -b "$PRUEBA_NAVI/cookies" "$BASE/api/publicaciones"
curl -i -b "$PRUEBA_NAVI/cookies" -X POST "$BASE/api/chat" \
  -H 'Content-Type: application/json' -H "X-CSRF-Token: $CSRF" -d '{"contenido":"Hola, Echo"}'
curl -i -b "$PRUEBA_NAVI/cookies" "$BASE/api/chat"
curl -i -b "$PRUEBA_NAVI/cookies" -X POST "$BASE/api/auth/logout" -H "X-CSRF-Token: $CSRF"
# Borra únicamente los archivos temporales creados por este ejemplo cuando termines.
```

Para iniciar una cuenta ya existente usa `POST /api/auth/login` con correo/password, conservando la misma obtención previa de sesión/CSRF. Actualiza el token y el archivo de cookies con su respuesta porque el login los renueva. Perfil: `PUT /api/auth/perfil {"descripcion":"..."}`. Preferencias: `PUT /api/auth/preferencias {"crt":8,"sonido":false,"acento":"azul","animaciones":true}`.

## Insomnia

Importa [insomnia-openapi.json](insomnia-openapi.json) mediante Import → File. Es una especificación OpenAPI 3.0.3 con los endpoints y cuerpos de ejemplo. Su estructura JSON y referencias se validaron; no se ejecutó la importación dentro de Insomnia.

Para el taller, selecciona el servidor local 8086 y ejecuta las peticiones en el orden 1–20 de la matriz. Sustituye `id` por el devuelto por PostgreSQL. El perfil académico evita que login/CSRF alteren esos códigos. Para el modo normal, primero consulta `/api/auth/sesion`, conserva la cookie y añade el valor `csrf` a la cabecera `X-CSRF-Token` de cada escritura; actualízalo al iniciar sesión.

## Revisión de interfaz

`scripts/visual.py` usa otra base desechable y recorre registro, CRUD, búsqueda, detalle, confirmación/cancelación, ventanas, publicaciones, chat, preferencias, XSS y logout/login. Captura 1366×768, 1920×1080 y 390×844. Registra errores de consola y peticiones fallidas. Los datos que aparecen en las imágenes se crearon explícitamente desde la interfaz durante esa prueba.
