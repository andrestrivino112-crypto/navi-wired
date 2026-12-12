# Cumplir la rúbrica del proyecto personal (integración SOAP ↔ CRUD) — plan

> Ronda 3. Autorizado por el usuario: «quiero que cumpla esos requerimientos» + «Sí, cumplir la rúbrica completa» + «Mantener sesión + CSRF y justificarlo».
> Revierte dos decisiones de la ronda 1 (SOAP con tabla propia `registro_externo`; «lo demás no lo modifiques»). Rúbrica: `Tarea 7.3 · Unidad 3`, sobre 10.

**Meta:** una sola entidad (`cliente`) con su tabla relacionada (`origen`), un solo `ClienteService` (interfaz) que usan el Servlet y el SOAP, validación en tres barreras con errores por campo, y el simulador como aplicación aparte con su propio puerto.

**Arquitectura:** `ClienteServlet` y `ExternoEndpoint` (presentación) → `ClienteService` (negocio, interfaz) → `ClienteRepository`/`OrigenRepository` (datos, JDBC). El módulo `externo` queda como adaptador SOAP + filtros; ya no tiene negocio ni tablas.

**Stack:** Spring Boot 4.1.2, Spring-WS, JDBC, MyBatis (lecturas), Bean Validation (`spring-boot-starter-validation`), PostgreSQL, React + Vite, simulador estático propio (`simulador/`).

## Requisitos de la rúbrica → dónde se cumplen

| Rúbrica | Decisión |
|---|---|
| 2+ tablas relacionadas; la relacionada usada en un select/listado | `origen` (catálogo) ← `cliente.origen_id` FK. El listado hace JOIN y muestra el origen; el filtro «Origen» del front es un select alimentado por el catálogo. |
| PK `BIGINT GENERATED ALWAYS AS IDENTITY`, FK, NOT NULL, UNIQUE, CHECK, snake_case, `origen` | `schema.sql` reescrito (BDs viejas conservan BIGSERIAL: migración aditiva, sin reconstruir tablas). |
| `bd.sql` desde cero con ≥5 filas por tabla + ER en `/docs` | `schema.sql` + `data.sql` (Spring los carga) y `docs/bd.sql` = ambos concatenados (una prueba exige que coincidan). ER en `docs/modelo-er.svg` y `.pdf`. |
| Servlet delgado → Service (interfaz) → Repository, DTO, ApiError | `ClienteService` pasa a interfaz + `ClienteServiceImpl`; `ErrorResponse` → `ApiError(mensaje, errores)`. |
| Bean Validation + 400 con errores por campo + front los muestra en el campo | `ClienteRequest` anotado (`@NotBlank @Size @Pattern`), `ValidadorCliente` los ejecuta con `jakarta.validation.Validator` y lanza `ValidacionException(errores)`; `JsonHttp` responde `{mensaje, errores:{campo:msg}}`; `ContactDialog` pone cada error en su campo. |
| Front: Guardar deshabilitado con errores | `FeedbackForm` calcula la validez en vivo y expone `invalid` al botón (todos los formularios, no solo contactos). |
| SOAP llama al mismo Service; Fault ante entrada inválida; registro aparece en el front | `ExternoEndpoint` → `ClienteService.registrarLote/consultarExterno`. Validación inválida ⇒ Fault `Client` (nada se guarda); UNIQUE ⇒ `duplicados`/`rechazados` en la respuesta. |
| Simulador aparte con su puerto | `simulador/` con `server.py` (puerto 8088) y proxy `/api/soap/*`; `local.py` lo arranca. Sale de `frontend/`. |
| Colección Insomnia/SoapUI con SOAP | `docs/insomnia-navi-wired.json` (REST + SOAP, incluido un Fault). |
| IA.md (6 apartados) / README (levantar 4 cosas + Conclusión) / preguntas | `IA.md` reescrito, README ampliado, `docs/defensa.md` (Anexo A → código). |
| JWT | No. Se mantiene sesión `HttpSession` + CSRF; `docs/defensa.md` lo justifica. |

## Restricciones globales

- No se hace commit ni push. No se lanzan subagentes (la revisión final es autorrevisión).
- Los 277 chequeos HTTP y los JUnit previos deben seguir verdes; si cambia un contrato (`ClienteResponse` gana campos), se adapta la prueba, no se oculta.
- Las verificaciones HTTP necesitan base vacía: arrancan el backend con `NAVI_SEMILLA=no` (la semilla no se carga). La BD de demo sí la lleva.
- `docs/evidencias/` (ignorado por git) se respalda antes de regresiones y se restaura después.
- La BD real del usuario (`navi_wired`) se migra sin perder sus filas; las tablas intermedias `registro_externo` y `sistema_externo` (solo contienen la carga sintética de pruebas) se eliminan a mano, no desde `schema.sql`.

## Tareas

1. **Esquema y semilla** — `schema.sql`, `data.sql`, `docs/bd.sql`, prueba de esquema (`EsquemaBdTest`, con base) y de copia (`BdSqlTest`, sin base).
2. **Dominio y validación** — `ApiError`, `ValidacionException`, `ClienteRequest` anotado, `ValidadorCliente`, `Cliente` con origen, `ClienteService` interfaz + impl, lote, repositorios.
3. **Servlet y lecturas** — `ClienteResponse` con origen, JOIN en MyBatis, filtro `origen`, listado sin parámetros acotado, `GET /api/origenes`.
4. **SOAP sobre el mismo Service** — `ExternoEndpoint`/`ExternoXml` reescritos, se elimina el negocio y los repositorios de `externo`, prueba de arquitectura de todo el flujo.
5. **Front principal** — columna y filtro de origen, errores del back en su campo, Guardar deshabilitado.
6. **Simulador aparte** — `simulador/` + `server.py` + `local.py`, opción «enviar sin validar» para mostrar el Fault.
7. **Scripts de verificación** — adaptar `verify*.py`, `test-externo.py`, `verify-soap-masivo.py`.
8. **Documentos** — ER, colección Insomnia, `soapreadme.md`, `docs/soap-externo.md`, `docs/arquitectura.md`, `docs/requisitos-taller.md`, README (+Conclusión), `IA.md`, `docs/defensa.md`.
9. **Verificación total y BD real** — regresión completa, carga de 200 000, Chromium, migración de `navi_wired`, autorrevisión.

## Review Focus

- Un lote con un solo registro inválido no guarda ninguno y el Fault dice cuál (posición y código).
- Reenviar el mismo lote devuelve `duplicados`, no error; un correo ya usado por otro cliente se informa como `rechazados` con motivo.
- 200 000 registros entran en `cliente` sin tumbar `/api/estado` y `GET /api/clientes` (sin parámetros) no devuelve 200 000 filas.
- Una BD creada por la versión anterior arranca con la nueva (migración aditiva, sin perder filas).
- El CHECK de la base y la regla Java aceptan y rechazan lo mismo (fixture `validacion.json`).
