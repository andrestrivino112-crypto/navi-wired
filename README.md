# NAVI WIRED

Proyecto académico de **Lenguajes II**. NAVI WIRED integra un directorio de contactos con una red social local. El módulo Cliente implementa altas, consultas, cambios y bajas con Jakarta Servlet, JDBC y PostgreSQL. El registro usa un servicio SOAP para comprobar el formato y el dígito verificador de la cédula ecuatoriana.

![Pantalla de acceso de NAVI WIRED](docs/capturas/acceso.webp)

## Guía de revisión

| Qué revisar | Dónde empezar | Qué comprobar |
| --- | --- | --- |
| CRUD de clientes | [Servlet](backend/src/main/java/ec/edu/naviwired/cliente/controller/ClienteServlet.java) · [Servicio](backend/src/main/java/ec/edu/naviwired/cliente/service/ClienteService.java) · [Repositorio JDBC](backend/src/main/java/ec/edu/naviwired/cliente/repository/JdbcClienteRepository.java) | Crear y editar un contacto, consultar el listado y eliminarlo. Un correo duplicado devuelve HTTP 409. |
| Registro por SOAP | [Contrato WSDL](backend/src/main/resources/wsdl/cedula.wsdl) · [Servicio de cédula](backend/src/main/java/ec/edu/naviwired/seguridad/service/CedulaService.java) · [Pruebas](backend/src/test/java/ec/edu/naviwired/seguridad/CedulaServiceTest.java) | El servicio comprueba provincia y dígito verificador. Una respuesta válida genera un reto aritmético de un solo uso asociado a la sesión. |
| Consultas y persistencia | [Esquema SQL](backend/src/main/resources/schema.sql) · [Mappers MyBatis](backend/src/main/resources/mappers) | Los filtros, el orden y la paginación de contactos, publicaciones y personas se resuelven en PostgreSQL. |
| Benchmark de usuarios | [Controladores Java](backend/src/main/java/ec/edu/naviwired/benchmark/controller) · [Medición en React](frontend/src/features/benchmark/api.js) | Desde **Amigos → Benchmark de usuarios**, comparar Spring MVC y un servlet manual sobre la misma consulta. La interfaz muestra mediana y p95 y permite descargar las muestras. |

## Ejecutar en local

En Linux se necesita un JDK 25 o superior, Python 3, Node.js 22.12 o superior con npm y las herramientas de PostgreSQL `initdb`, `pg_ctl`, `psql` y `createdb` en el `PATH`. Las notas de voz requieren `ffmpeg` y `ffprobe`. El primer arranque descarga las dependencias de Maven y npm.

```bash
git clone https://github.com/andrestrivino112-crypto/navi-wired.git
cd navi-wired
python3 scripts/local.py --open
```

Ejecuta el comando con tu usuario habitual. Abre la interfaz en **http://127.0.0.1:8086** e inicia la API en el puerto **8087**. El lanzador crea una base PostgreSQL local y guarda sus credenciales y datos en `.runtime/`. Para cerrar la interfaz y la API, pulsa Ctrl+C. Para detener también PostgreSQL, ejecuta `python3 scripts/local.py --stop-db`.

1. En **Crear cuenta**, introduce un alias y un correo de demostración, por ejemplo `revision@example.test`. Elige una contraseña de al menos ocho caracteres.
2. Usa el número sintético `0100000009` incluido en las pruebas. Pulsa **Verificar cédula**, responde a la suma y completa el registro. La comprobación es algorítmica y el número se descarta después de validarlo.
3. En **Contactos → Nuevo contacto**, crea un registro, búscalo por apellido, cambia el correo y elimínalo. Para probar **Amigos** y **Chats**, crea una segunda cuenta en otra sesión del navegador y acepta la solicitud de amistad.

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
