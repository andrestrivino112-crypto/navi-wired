# Matriz de cumplimiento del taller

> Esta matriz corresponde a la primera entrega del taller. Después se añadieron el origen de cada cliente, la validación por campo y el SOAP externo: la tabla `cliente` tiene más columnas, `ClienteService` es una interfaz y el listado sin parámetros se limita a 1 000 filas. El detalle actual está en [soap-externo.md](soap-externo.md).

Fuente leída: «Taller · CRUD completo del módulo CLIENTE con Servlet y PostgreSQL», MSc. Diego Alexander Yánez Flores, 13 de noviembre de 2026, 23 páginas. El PDF estaba en Descargas; no se copian sus credenciales ni se modifica el proyecto joyacrm vecino. La carpeta de NAVI estaba vacía; por eso se crea su POM.

Las rutas Java de la tabla son relativas a `backend/src/main/java/ec/edu/naviwired/`.

| Paso/requisito del PDF | Archivo o comportamiento | Verificación |
| --- | --- | --- |
| 0. Revisar estructura y POM | `backend/pom.xml`, POM agregador y `.mvn/wrapper/`, README; módulos equivalentes a joyacrm | Java 26 observado, release 25, Boot 4.1.2 descargado y compilado |
| 1. Tabla cliente exacta | `backend/src/main/resources/schema.sql`, cinco columnas, BIGSERIAL/UNIQUE | GET inicial vacío y SELECT real |
| 2. Configurar conexión e inicialización | `application.properties`, variables DB y `spring.sql.init.mode=always` | Conexión real y creación de tablas al arrancar |
| 3. Quitar persistencia en memoria | Solo `JdbcClienteRepository` activo | Inspección de fuentes; datos persisten tras reinicio |
| 4. Ampliar contrato | `cliente/repository/ClienteRepository.java`: siete operaciones del código del PDF | `PostgresRepositoryTest` + HTTP 1–20 |
| 5. Traducir SQLException | `cliente/repository/AccesoDatosException.java` | Caída de PostgreSQL produce 500 genérico y log técnico |
| 6. JDBC directo | `JdbcClienteRepository`: DataSource, PreparedStatement, ResultSet y try-with-resources | SQL real, concurrencia y recursos cerrados |
| Ampliación de consultas | DTO Request/Response y mappers MyBatis con filtros/paginación opcionales; el GET sin parámetros mantiene el contrato original | `verify-queries.py` y `visual.py --queries-only`, con PostgreSQL desechable |
| INSERT RETURNING id | `save`; id no procede del cuerpo | HTTP 2–3 y control de id arbitrario enviado |
| SELECT ordenado | `findAll` usa ORDER BY id | HTTP 4 y prueba de repositorio |
| UPDATE/DELETE con WHERE y filas afectadas | `update`, `deleteById` devuelven boolean | HTTP 6–7, 17, 20; ausencia concurrente en Java |
| Conflicto de correo | Servicio y SQLSTATE 23505 | HTTP 9, 18 y ocho inserciones concurrentes, un único éxito |
| 7. Cliente inexistente | `ClienteNoEncontradoException` | 404 en GET, PUT y DELETE |
| 8. Negocio y validación compartida | `ClienteService.validar`, `shared/exception/Validacion` | Obligatorios, formato, longitudes y normalización |
| Correo propio al actualizar | `existsByCorreoAndIdNot` | HTTP 6 y Java CRUD |
| Teléfono opcional | Ausente/nulo → cadena vacía | HTTP 3 y normalización adicional |
| 9. Servlet con GET/POST/PUT/DELETE | `cliente/controller/ClienteServlet.java`, extiende HttpServlet directamente | Casos 1–20 por HTTP real |
| JSON con Jackson del proyecto | `JsonHttp`, `tools.jackson.databind.json.JsonMapper` | JSON válido, roto, nulo y contenido sobrante |
| Lista sin envoltorio y cabecera | GET colección 200 + array + X-Total-Clientes | HTTP 1 y 4 |
| Objetos y estados exactos | GET detalle 200; POST 201; PUT 200; DELETE 204 vacío | HTTP 2–7; frontend no interpreta cuerpo 204 |
| Errores JSON `mensaje` | `JsonHttp.atender` dentro de los servlets | 400/404/405/409/415/500 reales |
| POST con id | 405 y Allow: GET, PUT, DELETE | HTTP 14 |
| Falta de id / id no numérico | `JsonHttp.id` | HTTP 15, 19 y DELETE sin id |
| 10. Registro servlet | `cliente/config/ClienteServletConfig.java`, `/api/clientes/*` | Colección, barra final y detalle accesibles |
| 11. Maven y arranque | Wrapper Apache, Spring Boot integrado | `maven-verify.log`, logs de arranque |
| 12. Ocho casos principales | `scripts/verify.py` obtiene ids reales | `evidencias/http-results.json` |
| Casos de error 9–20 | `scripts/verify.py` reproduce la tabla completa | Doce estados esperados comprobados |
| Anexos | `docs/evidencias/`, respuestas HTTP y capturas Chromium | No se atribuyen a Insomnia ni IntelliJ |

## Casos del PDF y respuestas verificadas

| # | Petición/acción | Esperado y observado |
| --- | --- | --- |
| 1 | GET inicial | 200, `[]`, contador 0 |
| 2 | POST María, `Maria@Mail.com` | 201, `maria@mail.com`, id generado |
| 3 | POST Carlos sin teléfono | 201, `telefono: ""` |
| 4 | GET ambos | 200, contador 2 |
| 5 | GET id de María | 200, objeto |
| 6 | PUT María José y teléfono | 200, cambios; permite correo propio |
| 7 | DELETE Carlos y GET posterior | 204 vacío; después 404 |
| 8 | Detener/iniciar proceso y GET | María conserva los cambios |
| 9 | Correo duplicado | 409 |
| 10 | Nombre ausente | 400 |
| 11 | Correo inválido | 400 |
| 12 | JSON mal formado | 400 |
| 13 | Texto plano | 415 |
| 14 | POST con id | 405 |
| 15 | Id no numérico | 400 |
| 16 | GET inexistente | 404 |
| 17 | PUT inexistente | 404 |
| 18 | PUT con correo de otro | 409 |
| 19 | PUT sin id | 400 |
| 20 | DELETE inexistente | 404 |

Los ids se extraen de cada respuesta, incluidos los reinicios y los casos de conflicto; no se presupone 1/2. El archivo de resultados conserva los ids concretos de la ejecución.

## Requisitos del producto añadidos al taller

| Requisito | Implementación | Evidencia |
| --- | --- | --- |
| Registro/login/logout/perfil | `seguridad` + tabla usuario | HTTP, pruebas Chromium, sesión renovada |
| Hash y datos privados | `UsuarioService`, DTO sin hash | Comprobación SQL de ausencia de contraseña plana y respuestas sin hash |
| CSRF/sesiones/permisos | `SeguridadFilter`, `Sesiones`, cookie Strict/HttpOnly | 401/403, renovación de sesión e invalidación |
| Académico explícito local | `application-academico.properties` + guard de dirección/remoto | Los 20 casos funcionan sin login; normal devuelve 401 |
| Muro y autoría | `publicacion`, límite 50 | CRUD, 403 de otro usuario y persistencia |
| Chat propio transaccional | `chat`, límite 80; par en transacción | Aislamiento entre cuentas, rollback y reinicio |
| Proveedores sustituibles | `ChatBotProvider`, reglas y Ollama | Reglas comprobadas; API caída usa alternativa con aviso |
| Escritorio y CRUD visual | `frontend/`, Fetch modular, ventanas y diálogos | Capturas auténticas y `browser-results.json` |
| Preferencias | Campo JSONB en usuario | Perfil, CRT, acento azul/cian/ámbar, movimiento y sonido persistentes |
| Secretos de entorno | `.env.example`, scripts locales | No hay credenciales reales en fuentes ni evidencias |

Queda a cargo del estudiante revisar la entrega y añadir las capturas específicamente solicitadas en Insomnia, el IDE y su cliente SQL. No se afirma una prueba de inferencia Ollama ni ejecución con JDK 25 en este equipo.

El rediseño Copland Blue mantiene los contratos del taller e incorpora pruebas de preferencias antiguas, navegación por pestañas, entradas animadas diferentes, pausa persistente y prioridad de reducir movimiento. Véase [diseño y referencias](diseno-copland.md).
