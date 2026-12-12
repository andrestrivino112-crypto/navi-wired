package ec.edu.naviwired.bd;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Aplica schema.sql y data.sql sobre un esquema vacío de PostgreSQL (search_path propio) y comprueba lo que pide la rúbrica:
 * PK de identidad, FK, UNIQUE, CHECK, snake_case, semilla de 5 filas por tabla y migración de una base anterior.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".*navi_junit$")
class EsquemaBdTest {
    static final String NUEVA = "bd_prueba_nueva", ANTIGUA = "bd_prueba_antigua";
    static final Set<String> TABLAS = Set.of("origen", "cliente", "usuario", "publicacion", "publicacion_reaccion",
            "chat_mensaje", "chat_memoria", "perfil_imagen", "amistad", "mensaje_directo");
    static DriverManagerDataSource ds;

    @BeforeAll static void conectar() throws Exception {
        ds = new DriverManagerDataSource(System.getenv("TEST_DB_URL"), System.getenv("TEST_DB_USER"), System.getenv("TEST_DB_PASSWORD"));
        for (String esquema : List.of(NUEVA, ANTIGUA)) try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
            s.execute("CREATE SCHEMA " + esquema);
        }
        aplicar(NUEVA, true);
    }

    @AfterAll static void limpiar() throws Exception {
        for (String esquema : List.of(NUEVA, ANTIGUA)) try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
        }
    }

    static Connection en(String esquema) throws SQLException {
        Connection c = ds.getConnection();
        try (Statement s = c.createStatement()) { s.execute("SET search_path TO " + esquema); }
        return c;
    }

    static void aplicar(String esquema, boolean conSemilla) throws Exception {
        try (Connection c = en(esquema)) {
            ScriptUtils.executeSqlScript(c, new ClassPathResource("schema.sql"));
            if (conSemilla) ScriptUtils.executeSqlScript(c, new ClassPathResource("data.sql"));
        }
    }

    static long contar(String esquema, String tabla) throws SQLException {
        try (Connection c = en(esquema); Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT count(*) FROM " + tabla)) {
            rs.next(); return rs.getLong(1);
        }
    }

    static List<String> consultar(String esquema, String sql) throws SQLException {
        try (Connection c = en(esquema); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            List<String> filas = new ArrayList<>();
            while (rs.next()) filas.add(rs.getString(1));
            return filas;
        }
    }

    @Test void elEsquemaTieneLasDiezTablas() throws Exception {
        assertEquals(TABLAS, new TreeSet<>(consultar(NUEVA, "SELECT table_name FROM information_schema.tables WHERE table_schema='" + NUEVA + "'")));
    }

    @Test void cadaTablaTieneAlMenosCincoFilasDeSemilla() throws Exception {
        for (String tabla : TABLAS) assertTrue(contar(NUEVA, tabla) >= 5, tabla + " debe tener 5 filas o más");
    }

    @Test void esquemaYSemillaSonIdempotentes() throws Exception {
        Map<String, Long> antes = new TreeMap<>();
        for (String tabla : TABLAS) antes.put(tabla, contar(NUEVA, tabla));
        aplicar(NUEVA, true);
        Map<String, Long> despues = new TreeMap<>();
        for (String tabla : TABLAS) despues.put(tabla, contar(NUEVA, tabla));
        assertEquals(antes, despues);
    }

    @Test void todaClavePrimariaConIdEsIdentidadGeneradaSiempre() throws Exception {
        List<String> sinIdentidad = consultar(NUEVA, "SELECT table_name FROM information_schema.columns WHERE table_schema='" + NUEVA
                + "' AND column_name='id' AND NOT (is_identity='YES' AND identity_generation='ALWAYS' AND data_type='bigint')");
        assertEquals(List.of(), sinIdentidad);
        assertEquals(7, consultar(NUEVA, "SELECT table_name FROM information_schema.columns WHERE table_schema='" + NUEVA + "' AND column_name='id'").size());
    }

    @Test void clienteReferenciaAOrigenConClaveForanea() throws Exception {
        assertEquals(List.of("origen"), consultar(NUEVA, "SELECT confrelid::regclass::text FROM pg_constraint WHERE contype='f' AND conrelid='" + NUEVA + ".cliente'::regclass"));
    }

    @Test void losNombresSonSnakeCase() throws Exception {
        List<String> malos = consultar(NUEVA, "SELECT table_name||'.'||column_name FROM information_schema.columns WHERE table_schema='" + NUEVA
                + "' AND (column_name !~ '^[a-z][a-z0-9_]*$' OR table_name !~ '^[a-z][a-z0-9_]*$')");
        assertEquals(List.of(), malos);
    }

    @Test void todoClienteTieneOrigenYSeListaConLaTablaRelacionada() throws Exception {
        assertEquals(contar(NUEVA, "cliente"), Long.parseLong(consultar(NUEVA, "SELECT count(*) FROM cliente c JOIN origen o ON o.id=c.origen_id").get(0)));
        assertEquals(List.of("NAVI", "SIM-FACT", "SIM-SUCURSAL"), consultar(NUEVA, "SELECT DISTINCT o.codigo FROM cliente c JOIN origen o ON o.id=c.origen_id ORDER BY 1"));
    }

    /** Devuelve el SQLState del fallo, o null si la fila se aceptó. */
    static String insertarCliente(String esquema, String correo, String telefono, String origen, String codigo) throws SQLException {
        try (Connection c = en(esquema); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO cliente(nombre,apellido,correo,telefono,origen_id,codigo_externo) VALUES ('Ana','Paz',?,?,(SELECT id FROM origen WHERE codigo=?),?)")) {
            ps.setString(1, correo); ps.setString(2, telefono); ps.setString(3, origen); ps.setString(4, codigo);
            ps.executeUpdate();
            return null;
        } catch (SQLException e) { return e.getSQLState(); }
    }

    @Test void checkRechazaCorreoConMayusculasYSinFormato() throws Exception {
        assertEquals("23514", insertarCliente(NUEVA, "A@B.CO", "", "NAVI", null));
        assertEquals("23514", insertarCliente(NUEVA, "sin-arroba", "", "NAVI", null));
        assertNull(insertarCliente(NUEVA, "ok.check@b.co", "", "NAVI", null));
    }

    @Test void checkRechazaTelefonoYCodigoInvalidos() throws Exception {
        assertEquals("23514", insertarCliente(NUEVA, "tel1@b.co", "abc", "NAVI", null));
        assertNull(insertarCliente(NUEVA, "tel2@b.co", "(02) 555-0000 ext 12", "NAVI", null));
        assertEquals("23514", insertarCliente(NUEVA, "cod1@b.co", "", "SIM-FACT", "con espacio"));
    }

    @Test void uniqueRechazaCorreoRepetidoYCodigoRepetidoEnElMismoOrigen() throws Exception {
        assertNull(insertarCliente(NUEVA, "uk1@b.co", "", "SIM-FACT", "UK-1"));
        assertEquals("23505", insertarCliente(NUEVA, "uk1@b.co", "", "NAVI", null), "mismo correo");
        assertEquals("23505", insertarCliente(NUEVA, "uk2@b.co", "", "SIM-FACT", "UK-1"), "mismo (origen, código)");
        assertNull(insertarCliente(NUEVA, "uk3@b.co", "", "SIM-SUCURSAL", "UK-1"), "el mismo código en otro origen es otro cliente");
    }

    @Test void fkRechazaUnOrigenInexistente() throws Exception {
        try (Connection c = en(NUEVA); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO cliente(nombre,apellido,correo,origen_id) VALUES ('A','B','fk@b.co',?)")) {
            ps.setLong(1, Long.MAX_VALUE);
            assertEquals("23503", assertThrows(SQLException.class, ps::executeUpdate).getSQLState());
        }
    }

    @Test void unaBaseDeLaVersionAnteriorSeMigraSinPerderFilas() throws Exception {
        try (Connection c = en(ANTIGUA); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE cliente (id BIGSERIAL PRIMARY KEY, nombre VARCHAR(80) NOT NULL, apellido VARCHAR(80) NOT NULL, "
                    + "correo VARCHAR(120) NOT NULL UNIQUE, telefono VARCHAR(20) NOT NULL DEFAULT '')");
            s.execute("INSERT INTO cliente(nombre,apellido,correo,telefono) VALUES ('Vieja','Fila','vieja@navi.local','0991112233'),('Otra','Fila','otra@navi.local','')");
        }
        aplicar(ANTIGUA, false);
        aplicar(ANTIGUA, false);
        assertEquals(List.of("vieja@navi.local/NAVI", "otra@navi.local/NAVI"),
                consultar(ANTIGUA, "SELECT c.correo||'/'||o.codigo FROM cliente c JOIN origen o ON o.id=c.origen_id ORDER BY c.id"));
        assertEquals("23514", insertarCliente(ANTIGUA, "MAYUS@B.CO", "", "NAVI", null), "la base antigua también recibe los CHECK");
        assertEquals("23505", insertarCliente(ANTIGUA, "vieja@navi.local", "", "NAVI", null));
    }
}
