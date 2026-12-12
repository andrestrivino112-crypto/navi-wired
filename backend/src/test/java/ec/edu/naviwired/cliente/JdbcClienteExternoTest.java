package ec.edu.naviwired.cliente;

import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Contra PostgreSQL real: la inserción masiva con ON CONFLICT, la búsqueda por origen y el JOIN con la tabla relacionada. */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".*navi_junit$")
class JdbcClienteExternoTest {
    static DriverManagerDataSource ds;
    static JdbcClienteRepository clientes;
    static JdbcClienteExternoRepository externos;
    static JdbcOrigenRepository origenes;
    static final String P = "jx" + UUID.randomUUID().toString().substring(0, 6);

    @BeforeAll static void conectar() {
        ds = new DriverManagerDataSource(System.getenv("TEST_DB_URL"), System.getenv("TEST_DB_USER"), System.getenv("TEST_DB_PASSWORD"));
        clientes = new JdbcClienteRepository(ds); externos = new JdbcClienteExternoRepository(ds); origenes = new JdbcOrigenRepository(ds);
    }

    @AfterEach void limpiar() throws Exception {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM cliente WHERE correo LIKE ?")) {
            ps.setString(1, P + "%"); ps.executeUpdate();
        }
    }

    static Cliente ext(String origen, String codigo, String correo) { return Cliente.nuevo("Ana", "Paz", P + correo + "@x.co", "", origen, codigo); }

    @Test void elCatalogoTieneNaviInternoYSistemasExternos() {
        var todos = origenes.listar();
        assertEquals("NAVI", todos.get(0).codigo()); assertEquals("interno", todos.get(0).tipo());
        assertTrue(todos.size() >= 5);
        assertTrue(origenes.externoActivo("SIM-FACT").isPresent());
        assertTrue(origenes.externoActivo("NAVI").isEmpty(), "NAVI no es un sistema externo");
        assertTrue(origenes.externoActivo("NO-EXISTE").isEmpty());
    }

    @Test void saveDevuelveLaFilaUnidaConSuOrigen() {
        var g = clientes.save(Cliente.nuevo("María", "Pérez", P + "m@x.co", "0991112233", "NAVI", null));
        assertNotNull(g.id()); assertEquals("NAVI", g.origen()); assertEquals("NAVI WIRED (ingreso manual)", g.origenNombre()); assertNull(g.codigoExterno());
        assertEquals(g, clientes.findById(g.id()).orElseThrow());
        assertTrue(clientes.findAll(Integer.MAX_VALUE).stream().anyMatch(c -> c.id().equals(g.id())));
    }

    @Test void insertarLoteDevuelveSoloLosCodigosInsertadosYOmiteLosUnique() {
        assertEquals(Set.of("A1", "A2", "A3"), externos.insertarLote("SIM-FACT", List.of(ext("SIM-FACT", "A1", "1"), ext("SIM-FACT", "A2", "2"), ext("SIM-FACT", "A3", "3"))));
        // A1 ya existe (mismo origen y código); B9 usa el correo de A2 (UNIQUE correo); A4 es nuevo.
        var segundo = externos.insertarLote("SIM-FACT", List.of(ext("SIM-FACT", "A1", "9"), ext("SIM-FACT", "B9", "2"), ext("SIM-FACT", "A4", "4")));
        assertEquals(Set.of("A4"), segundo);
        assertEquals(Set.of("A1", "A4"), externos.codigosExistentes("SIM-FACT", List.of("A1", "B9", "A4")));
    }

    @Test void elMismoCodigoEnOtroOrigenEsOtroCliente() {
        externos.insertarLote("SIM-FACT", List.of(ext("SIM-FACT", "Z1", "z1")));
        assertEquals(Set.of("Z1"), externos.insertarLote("SIM-SUCURSAL", List.of(ext("SIM-SUCURSAL", "Z1", "z2"))));
        assertEquals(1, externos.buscar("SIM-SUCURSAL", "Z1", null, 20).size());
        assertEquals("SIM-SUCURSAL", externos.buscar("SIM-SUCURSAL", "Z1", null, 20).get(0).origen());
    }

    @Test void buscarPorCodigoPorCorreoOPorAmbos() {
        clientes.save(Cliente.nuevo("Manual", "Navi", P + "man@x.co", "", "NAVI", null));
        externos.insertarLote("SIM-FACT", List.of(ext("SIM-FACT", "F1", "f1"), ext("SIM-FACT", "F2", "f2")));
        assertEquals(1, externos.buscar("SIM-FACT", "F1", null, 20).size());
        assertEquals("NAVI", externos.buscar("SIM-FACT", null, P + "man@x.co", 20).get(0).origen(), "un correo se busca en todo NAVI");
        assertEquals(1, externos.buscar("SIM-FACT", "F2", P + "f2@x.co", 20).size());
        assertTrue(externos.buscar("SIM-FACT", "F1", P + "f2@x.co", 20).isEmpty(), "con ambos criterios deben coincidir los dos");
        assertTrue(externos.buscar("SIM-FACT", null, null, 20).isEmpty(), "sin criterios no devuelve nada");
        assertTrue(externos.buscar("SIM-SUCURSAL", "F1", null, 20).isEmpty(), "el código solo existe dentro de su origen");
    }

    @Test void contarPorOrigenCuentaSoloEseOrigen() {
        long antes = externos.contarPorOrigen("SIM-BANCO");
        externos.insertarLote("SIM-BANCO", List.of(ext("SIM-BANCO", "C1", "c1"), ext("SIM-BANCO", "C2", "c2")));
        assertEquals(antes + 2, externos.contarPorOrigen("SIM-BANCO"));
    }

    @Test void unOrigenInexistenteNoInsertaNadaNiFalla() {
        assertEquals(Set.of(), externos.insertarLote("NO-EXISTE", List.of(ext("NO-EXISTE", "X1", "x1"))));
    }
}
