package ec.edu.naviwired.cliente;

import ec.edu.naviwired.cliente.exception.ClienteDuplicadoException;
import ec.edu.naviwired.cliente.exception.ClienteNoEncontradoException;
import ec.edu.naviwired.cliente.exception.LoteInvalidoException;
import ec.edu.naviwired.cliente.exception.OrigenDesconocidoException;

import ec.edu.naviwired.cliente.dto.request.*;
import ec.edu.naviwired.cliente.dto.response.LoteResponse;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.model.Origen;
import ec.edu.naviwired.cliente.service.*;
import ec.edu.naviwired.shared.exception.ValidacionException;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

/** El servicio real con sus colaboradores reales; solo el acceso a datos es falso y respeta los UNIQUE como PostgreSQL. */
class ClienteServiceTest {
    final FakesCliente.RepoFalso repo = new FakesCliente.RepoFalso();
    final ClienteService servicio = FakesCliente.servicioSobre(repo);

    static ClienteRequest datos(String correo) { return new ClienteRequest("Ana", "Paz", correo, ""); }
    static ClienteExternoRequest reg(int n) { return new ClienteExternoRequest("EXT-" + n, new ClienteRequest("Ana" + n, "Paz", "ana" + n + "@x.co", "")); }
    static List<ClienteExternoRequest> regs(int desde, int cuantos) { return IntStream.range(desde, desde + cuantos).mapToObj(ClienteServiceTest::reg).toList(); }
    static void invariante(LoteResponse r) { assertEquals(r.recibidos(), r.insertados() + r.duplicados() + r.rechazados(), r.toString()); }

    // ── CRUD (el mismo servicio que usa el Servlet) ─────────────────────────────────────────────────
    @Test void registrarClienteGuardaConOrigenNaviYSinCodigo() {
        var c = servicio.registrarCliente(new ClienteRequest(" Ana ", "Paz", " ANA@X.CO ", null));
        assertEquals("ana@x.co", c.correo()); assertEquals("", c.telefono());
        assertEquals("NAVI", c.origen()); assertNull(c.codigoExterno());
    }

    @Test void registrarClienteConCorreoRepetidoLanzaDuplicado() {
        servicio.registrarCliente(datos("ana@x.co"));
        assertThrows(ClienteDuplicadoException.class, () -> servicio.registrarCliente(datos("ANA@x.co")));
    }

    @Test void registrarClienteInvalidoInformaCadaCampo() {
        var e = assertThrows(ValidacionException.class, () -> servicio.registrarCliente(new ClienteRequest("", "Paz", "malo", "")));
        assertEquals(Set.of("nombre", "correo"), e.errores().keySet());
        assertEquals(0, repo.count(), "no se guarda nada");
    }

    @Test void actualizarConservaElOrigenYDetectaCorreoAjenoYAusencia() {
        var a = servicio.registrarCliente(datos("a@x.co")); var b = servicio.registrarCliente(datos("b@x.co"));
        var nuevo = servicio.actualizarCliente(a.id(), new ClienteRequest("Ana María", "Paz", "A@X.CO", "0991112233"));
        assertEquals("Ana María", nuevo.nombre()); assertEquals("NAVI", repo.findById(a.id()).orElseThrow().origen());
        assertThrows(ClienteDuplicadoException.class, () -> servicio.actualizarCliente(a.id(), datos(b.correo())));
        assertThrows(ClienteNoEncontradoException.class, () -> servicio.actualizarCliente(999L, datos("z@x.co")));
    }

    @Test void eliminarYObtenerInexistenteLanzanNoEncontrado() {
        assertThrows(ClienteNoEncontradoException.class, () -> servicio.eliminarCliente(7L));
        assertThrows(ClienteNoEncontradoException.class, () -> servicio.obtenerCliente(7L));
        var c = servicio.registrarCliente(datos("a@x.co"));
        servicio.eliminarCliente(c.id());
        assertEquals(0, servicio.contarClientes());
    }

    @Test void listarClientesPideComoMaximoMilFilas() {
        servicio.listarClientes();
        assertEquals(ClienteServiceImpl.MAX_LISTADO, repo.ultimoLimite);
        assertEquals(1000, ClienteServiceImpl.MAX_LISTADO);
    }

    @Test void elCatalogoDeOrigenesSale_delRepositorio() {
        assertEquals(List.of("NAVI", "SIM-FACT"), servicio.listarOrigenes().stream().map(Origen::codigo).toList());
    }

    // ── Lote (el mismo servicio que usa el endpoint SOAP) ───────────────────────────────────────────
    @Test void loteNuloVacioOMayorDe2000EsInvalidoYElLimiteSeAcepta() {
        assertThrows(LoteInvalidoException.class, () -> servicio.registrarLote(new LoteExternoRequest("SIM-FACT", null)));
        assertThrows(LoteInvalidoException.class, () -> servicio.registrarLote(new LoteExternoRequest("SIM-FACT", List.of())));
        assertThrows(LoteInvalidoException.class, () -> servicio.registrarLote(new LoteExternoRequest("SIM-FACT", regs(0, 2001))));
        assertEquals(1, servicio.registrarLote(new LoteExternoRequest("SIM-FACT", regs(5000, 1))).insertados());
        assertEquals(2000, servicio.registrarLote(new LoteExternoRequest("SIM-FACT", regs(0, 2000))).insertados());
    }

    @Test void origenEnBlancoEsLoteInvalidoYOrigenDesconocidoOInternoNoSeAcepta() {
        assertThrows(LoteInvalidoException.class, () -> servicio.registrarLote(new LoteExternoRequest("  ", regs(0, 1))));
        assertThrows(OrigenDesconocidoException.class, () -> servicio.registrarLote(new LoteExternoRequest("NO-EXISTE", regs(0, 1))));
        assertThrows(OrigenDesconocidoException.class, () -> servicio.registrarLote(new LoteExternoRequest("NAVI", regs(0, 1))), "por SOAP no se escribe como NAVI");
        assertThrows(OrigenDesconocidoException.class, () -> servicio.consultarExterno(new BusquedaExternaRequest("NO-EXISTE", null, null)));
        assertThrows(LoteInvalidoException.class, () -> servicio.consultarExterno(new BusquedaExternaRequest(null, null, null)));
    }

    @Test void unSoloRegistroInvalidoRechazaElLoteCompletoYDiceCual() {
        var lote = new ArrayList<>(regs(1, 3));
        lote.add(new ClienteExternoRequest("EXT-4", new ClienteRequest("Ana", "Paz", "sin-arroba", "")));
        var e = assertThrows(LoteInvalidoException.class, () -> servicio.registrarLote(new LoteExternoRequest("SIM-FACT", lote)));
        assertTrue(e.getMessage().contains("#4") && e.getMessage().contains("EXT-4") && e.getMessage().contains("correo"), e.getMessage());
        assertEquals(0, repo.count(), "no se guardó ninguno de los tres válidos");
    }

    @Test void cuentaInsertadosYDuplicadosYReenviarNoInsertaNada() {
        var lote = new LoteExternoRequest("SIM-FACT", regs(0, 100));
        var primero = servicio.registrarLote(lote);
        assertEquals(100, primero.insertados()); invariante(primero);
        var segundo = servicio.registrarLote(lote);
        assertEquals(0, segundo.insertados()); assertEquals(100, segundo.duplicados()); assertEquals(0, segundo.rechazados());
        invariante(segundo);
        assertEquals(100, repo.count());
    }

    @Test void unCodigoRepetidoDentroDelLoteCuentaComoDuplicado() {
        var lote = new ArrayList<>(regs(1, 3)); lote.add(reg(1));
        var r = servicio.registrarLote(new LoteExternoRequest("SIM-FACT", lote));
        assertEquals(4, r.recibidos()); assertEquals(3, r.insertados()); assertEquals(1, r.duplicados()); invariante(r);
    }

    @Test void unCorreoQueYaEsDeOtroClienteSeRechazaConMotivoEnLaRespuesta() {
        servicio.registrarCliente(datos("ana1@x.co"));                 // ya lo usa un cliente de NAVI
        var r = servicio.registrarLote(new LoteExternoRequest("SIM-FACT", regs(1, 3)));   // EXT-1 trae ana1@x.co
        assertEquals(2, r.insertados()); assertEquals(0, r.duplicados()); assertEquals(1, r.rechazados()); invariante(r);
        assertEquals("EXT-1", r.rechazos().get(0).codigoExterno());
        assertEquals(1, r.rechazos().get(0).posicion());
        assertTrue(r.rechazos().get(0).motivo().contains("correo"), r.rechazos().get(0).motivo());
    }

    @Test void losRechazosDelDetalleSeLimitanAVeinte() {
        for (int i = 0; i < 50; i++) servicio.registrarCliente(datos("ana" + i + "@x.co"));
        var r = servicio.registrarLote(new LoteExternoRequest("SIM-FACT", regs(0, 50)));
        assertEquals(50, r.rechazados()); assertEquals(20, r.rechazos().size()); invariante(r);
    }

    @Test void caracteresEspecialesLleganIntactosAlRepositorio() {
        String nombre = "Zoë <&> \"O'Neil\" 😀";
        servicio.registrarLote(new LoteExternoRequest("SIM-FACT", List.of(new ClienteExternoRequest("EXT-9", new ClienteRequest(nombre, "Paz", "z@x.co", "")))));
        assertEquals(nombre, repo.filas.values().iterator().next().nombre());
    }

    // ── Consulta ────────────────────────────────────────────────────────────────────────────────────
    @Test void consultarSinCriterioDevuelveSoloElTotalDelOrigen() {
        servicio.registrarLote(new LoteExternoRequest("SIM-FACT", regs(0, 3)));
        servicio.registrarCliente(datos("manual@x.co"));
        var r = servicio.consultarExterno(new BusquedaExternaRequest("SIM-FACT", null, null));
        assertEquals(3, r.total()); assertTrue(r.clientes().isEmpty()); assertEquals(0, repo.busquedas);
    }

    @Test void consultarPorCodigoNormalizaElCorreoYLimitaAVeinte() {
        var mismos = IntStream.range(0, 30).mapToObj(i -> new ClienteExternoRequest("EXT-" + i, new ClienteRequest("Ana", "Paz", "igual" + i + "@x.co", ""))).toList();
        servicio.registrarLote(new LoteExternoRequest("SIM-FACT", mismos));
        assertEquals("EXT-3", servicio.consultarExterno(new BusquedaExternaRequest("SIM-FACT", "EXT-3", null)).clientes().get(0).codigoExterno());
        servicio.consultarExterno(new BusquedaExternaRequest("SIM-FACT", null, "  IGUAL3@X.CO "));
        assertEquals("igual3@x.co", repo.ultimoCorreoBuscado);
    }

    @Test void unCorreoSeBuscaEnTodoNaviAunqueSeaDeUnClienteManual() {
        servicio.registrarCliente(datos("manual@x.co"));
        var r = servicio.consultarExterno(new BusquedaExternaRequest("SIM-FACT", null, "manual@x.co"));
        assertEquals(1, r.clientes().size());
        assertEquals("NAVI", r.clientes().get(0).origen());
    }
}
