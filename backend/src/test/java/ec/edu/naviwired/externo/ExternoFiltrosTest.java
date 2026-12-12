package ec.edu.naviwired.externo;

import ec.edu.naviwired.externo.filter.ClaveFiltro;
import ec.edu.naviwired.externo.filter.ConcurrenciaFiltro;
import ec.edu.naviwired.externo.filter.TamanoFiltro;
import jakarta.servlet.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** Tres filtros, una responsabilidad cada uno: clave, tamaño y concurrencia. Juntos forman la cadena de entrada. */
class ExternoFiltrosTest {
    static final String CLAVE = "clave-de-prueba-0123456789";
    static final int DOS_MIB = 2 * 1024 * 1024;
    final AtomicInteger pasaron = new AtomicInteger();
    final FilterChain cadena = (req, res) -> pasaron.incrementAndGet();

    static MockHttpServletRequest peticion(String clave, byte[] cuerpo) {
        var req = new MockHttpServletRequest("POST", "/api/soap/externo");
        if (clave != null) req.addHeader("X-Api-Key", clave);
        if (cuerpo != null) req.setContent(cuerpo);
        return req;
    }
    static String faultcode(MockHttpServletResponse res) throws Exception {
        assertTrue(res.getContentType().startsWith("text/xml"), res.getContentType());
        Document d = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(res.getContentAsString())));
        return d.getElementsByTagName("faultcode").item(0).getTextContent();
    }

    /** Cadena como la registra ExternoConfig: clave → tamaño → concurrencia → destino. */
    FilterChain cadenaCompleta(int permisos, FilterChain destino) {
        Filter clave = new ClaveFiltro(CLAVE), tamano = new TamanoFiltro(), concurrencia = new ConcurrenciaFiltro(permisos);
        return (rq, rs) -> clave.doFilter(rq, rs, (a, b) -> tamano.doFilter(a, b, (c, d) -> concurrencia.doFilter(c, d, destino)));
    }

    // ---- ClaveFiltro
    @Test void sinClaveYConClaveIncorrectaDan401ConFaultYNoLlegaALaCadena() throws Exception {
        var filtro = new ClaveFiltro(CLAVE);
        for (String recibida : new String[]{null, "", "otra", CLAVE.toUpperCase(), CLAVE + "x", CLAVE.substring(1)}) {
            var res = new MockHttpServletResponse();
            filtro.doFilter(peticion(recibida, new byte[10]), res, cadena);
            assertEquals(401, res.getStatus(), "clave " + recibida);
            assertTrue(faultcode(res).endsWith("Client"));
        }
        assertEquals(0, pasaron.get());
    }

    @Test void claveCorrectaPasaALaCadena() throws Exception {
        var res = new MockHttpServletResponse();
        new ClaveFiltro(CLAVE).doFilter(peticion(CLAVE, new byte[10]), res, cadena);
        assertEquals(1, pasaron.get()); assertEquals(200, res.getStatus());
    }

    // ---- TamanoFiltro
    @Test void cuerpoSinLongitudOMayorDe2MiBDa413SinLeerlo() throws Exception {
        var filtro = new TamanoFiltro();
        var sinLongitud = new MockHttpServletResponse();
        filtro.doFilter(peticion(CLAVE, null), sinLongitud, cadena);
        assertEquals(413, sinLongitud.getStatus()); assertTrue(faultcode(sinLongitud).endsWith("Client"));
        var grande = new MockHttpServletResponse();
        filtro.doFilter(peticion(CLAVE, new byte[DOS_MIB + 1]), grande, cadena);
        assertEquals(413, grande.getStatus());
        assertEquals(0, pasaron.get());
        var justo = new MockHttpServletResponse();
        filtro.doFilter(peticion(CLAVE, new byte[DOS_MIB]), justo, cadena);
        assertEquals(200, justo.getStatus()); assertEquals(1, pasaron.get());
        assertEquals(DOS_MIB, TamanoFiltro.MAX_CUERPO);
    }

    // ---- ConcurrenciaFiltro
    @Test void elTercerLoteSimultaneoRecibe503ConRetryAfterYOcupado() throws Exception {
        var filtro = new ConcurrenciaFiltro(2);
        var entraron = new CountDownLatch(2);
        var soltar = new CountDownLatch(1);
        FilterChain bloqueante = (req, res) -> { entraron.countDown(); try { soltar.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { throw new ServletException(e); } };
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2; i++) pool.submit(() -> { filtro.doFilter(peticion(CLAVE, new byte[10]), new MockHttpServletResponse(), bloqueante); return null; });
            assertTrue(entraron.await(5, TimeUnit.SECONDS));
            var tercero = new MockHttpServletResponse();
            filtro.doFilter(peticion(CLAVE, new byte[10]), tercero, cadena);
            assertEquals(503, tercero.getStatus());
            assertEquals("1", tercero.getHeader("Retry-After"));
            assertTrue(tercero.getContentAsString().contains("<codigo>OCUPADO</codigo>"));
            assertTrue(faultcode(tercero).endsWith("Server"));
            assertEquals(0, pasaron.get());
            soltar.countDown();
        }
        var despues = new MockHttpServletResponse();
        filtro.doFilter(peticion(CLAVE, new byte[10]), despues, cadena);
        assertEquals(200, despues.getStatus(), "al terminar los lotes se liberan los permisos");
    }

    @Test void elPermisoSeLiberaSiLaCadenaFalla() throws Exception {
        var filtro = new ConcurrenciaFiltro(2);
        FilterChain falla = (req, res) -> { throw new IllegalStateException("fallo simulado"); };
        for (int i = 0; i < 3; i++)
            assertThrows(IllegalStateException.class, () -> filtro.doFilter(peticion(CLAVE, new byte[10]), new MockHttpServletResponse(), falla));
        var res = new MockHttpServletResponse();
        filtro.doFilter(peticion(CLAVE, new byte[10]), res, cadena);
        assertEquals(200, res.getStatus(), "tras tres fallos el servicio no queda saturado");
        assertEquals(1, pasaron.get());
    }

    // ---- composición
    @Test void laCadenaCompletaAplicaCadaControlEnSuOrden() throws Exception {
        var cadenaReal = cadenaCompleta(2, cadena);
        var sinClave = new MockHttpServletResponse();
        cadenaReal.doFilter(peticion(null, new byte[DOS_MIB + 1]), sinClave);
        assertEquals(401, sinClave.getStatus(), "la clave se revisa antes que el tamaño");
        var grande = new MockHttpServletResponse();
        cadenaReal.doFilter(peticion(CLAVE, new byte[DOS_MIB + 1]), grande);
        assertEquals(413, grande.getStatus());
        assertEquals(0, pasaron.get());
        var bien = new MockHttpServletResponse();
        cadenaReal.doFilter(peticion(CLAVE, new byte[10]), bien);
        assertEquals(200, bien.getStatus()); assertEquals(1, pasaron.get());
    }
}
