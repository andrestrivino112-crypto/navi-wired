package ec.edu.naviwired.bd;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

/** docs/bd.sql es lo que se entrega y se presenta: debe ser exactamente schema.sql + data.sql, sin retoques a mano. */
class BdSqlTest {
    static final Path RAIZ = Files.isDirectory(Path.of("src/main/resources")) ? Path.of("..") : Path.of(".");
    static final Path RECURSOS = RAIZ.resolve("backend/src/main/resources");

    static String leer(Path ruta) throws IOException { return Files.readString(ruta, StandardCharsets.UTF_8); }

    @Test void docsBdSqlEsElEsquemaMasLaSemilla() throws IOException {
        Path bd = RAIZ.resolve("docs/bd.sql");
        assertTrue(Files.isRegularFile(bd), "falta docs/bd.sql: ejecuta python3 scripts/generar-bd-sql.py");
        String esperado = leer(RECURSOS.resolve("schema.sql")) + "\n" + leer(RECURSOS.resolve("data.sql"));
        String real = leer(bd);
        assertTrue(real.endsWith(esperado), "docs/bd.sql está desactualizado: ejecuta python3 scripts/generar-bd-sql.py");
        assertTrue(real.startsWith("-- bd.sql"), "docs/bd.sql debe empezar con su cabecera");
    }

    @Test void noHayScriptsDeEsquemaDuplicadosNiTablasIntermedias() {
        assertFalse(Files.exists(RECURSOS.resolve("schema-all.sql")), "schema-all.sql ya no existe: todo está en schema.sql");
        assertFalse(Files.exists(RECURSOS.resolve("data-all.sql")), "data-all.sql ya no existe: la semilla está en data.sql");
    }
}
