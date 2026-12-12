# Backend NAVI WIRED

API independiente con Spring Boot 4.1.2, Java release 25, Jakarta Servlet, JDBC, MyBatis Starter 4.1.0 y PostgreSQL. No contiene ni sirve el frontend. Su artefacto es `backend/target/navi-wired-1.0.0.jar`.

Desde la raíz del repositorio, este comando inicia el proyecto completo —API, frontend y base local—:

```bash
python3 scripts/local.py --open
```

La interfaz se abre en `http://127.0.0.1:8086` y la API escucha en `http://127.0.0.1:8087`. El lanzador prepara PostgreSQL local automáticamente. También inicia el sistema externo simulado en `http://127.0.0.1:8088`. Pulsa Ctrl+C para cerrar las tres aplicaciones.

Para una base configurada manualmente, exporta `DB_URL`, `DB_USER`, `DB_PASSWORD` y opcionalmente `SERVER_PORT=8087`, y ejecuta:

```bash
./mvnw -f backend/pom.xml spring-boot:run
```

El puerto de Spring Boot sin configurar es 8080. También puedes abrir este `pom.xml` en IntelliJ o ejecutar `mvn spring-boot:run` desde `backend/` si tienes Maven. `./mvnw clean verify` desde la raíz utiliza el POM agregador. El compilador requiere JDK 25 o superior; en este equipo se verificó con JDK 26.

`src/main/java/ec/edu/naviwired/` contiene módulos `cliente`, `externo`, `benchmark`, `seguridad`, `publicacion`, `social`, `chat`, `perfil` y utilidades compartidas. Cada módulo separa Servlet, servicio y repositorio JDBC. `src/main/resources/schema.sql` crea/amplía el esquema y el catálogo de orígenes; `data.sql` carga datos de demostración, salvo con `NAVI_SEMILLA=ninguna`.

Los paquetes `dto` separan `request/` y `response/`. Los mappers DTO construyen las respuestas de transporte sin exponer modelos de credenciales. Los mappers SQL MyBatis se encuentran en `src/main/resources/mappers/`, con interfaces `@Mapper` en Cliente, Publicación y Social. Las consultas paginadas usan `<choose>`, `<when>`, `<otherwise>`, parámetros enlazados, COUNT y LIMIT/OFFSET; el CRUD usa JDBC. Los servicios `ConsultaClientesService`, `ConsultaPublicacionesService` y `ConsultaPersonasService` ejecutan conteo y selección en una instantánea de solo lectura. Consulta [contrato y ejemplos](../docs/consultas-mybatis.md).

La sesión y CSRF son obligatorios en el modo normal. Solo el perfil académico explícito exime el CRUD Cliente desde loopback. El backend valida autoría y pertenencia antes de devolver mensajes/adjuntos. `ffmpeg` y `ffprobe` en PATH son necesarios para validar y normalizar voz. El origen permitido se comprueba por petición; no se habilita CORS global para separar procesos.

Pruebas completas con PostgreSQL desechable, desde la raíz:

```bash
python3 scripts/verify.py
python3 scripts/verify-social.py
python3 scripts/verify-queries.py
python3 scripts/verify-separation.py
```

Consulta [arquitectura](../docs/arquitectura.md), [API social/Postman](../docs/api-social.md), [contrato académico](../docs/pruebas-http.md) y [consultas SQL](../docs/consultas-social.sql).
