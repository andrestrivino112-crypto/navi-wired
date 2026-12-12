package ec.edu.naviwired.externo;

import ec.edu.naviwired.seguridad.filter.SeguridadFilter;
import ec.edu.naviwired.shared.http.JsonHttp;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import tools.jackson.databind.json.JsonMapper;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** La única edición a SeguridadFilter abre dos rutas concretas; todo lo demás debe seguir igual. */
class SeguridadFilterExternoTest {
    final SeguridadFilter filtro = new SeguridadFilter(new JsonHttp(JsonMapper.builder().build()), false);
    final AtomicInteger pasaron = new AtomicInteger();
    final FilterChain cadena = (req, res) -> pasaron.incrementAndGet();

    private MockHttpServletResponse enviar(String metodo, String ruta) throws Exception {
        var res = new MockHttpServletResponse();
        filtro.doFilter(new MockHttpServletRequest(metodo, ruta), res, cadena);
        return res;
    }

    @Test void postYWsdlDelExternoPasanSinSesionNiCsrf() throws Exception {
        assertEquals(200, enviar("POST", "/api/soap/externo").getStatus());
        assertEquals(200, enviar("GET", "/api/soap/externo.wsdl").getStatus());
        assertEquals(2, pasaron.get());
    }

    @Test void otrasRutasSoapSiguenDando404() throws Exception {
        assertEquals(404, enviar("POST", "/api/soap/otro").getStatus());
        assertEquals(404, enviar("GET", "/api/soap/externo").getStatus());
        assertEquals(404, enviar("POST", "/api/soap/externo.wsdl").getStatus());
        assertEquals(404, enviar("PUT", "/api/soap/externo").getStatus());
        assertEquals(0, pasaron.get());
    }

    @Test void elSoapDeCedulaYLaApiRestConservanSuComportamiento() throws Exception {
        assertEquals(413, enviar("POST", "/api/soap/cedula").getStatus(), "sin Content-Length sigue dando 413");
        var conCuerpo = new MockHttpServletRequest("POST", "/api/soap/cedula");
        conCuerpo.setContent(new byte[10]);
        var res = new MockHttpServletResponse();
        filtro.doFilter(conCuerpo, res, cadena);
        assertEquals(403, res.getStatus(), "con cuerpo sigue exigiendo CSRF");
        assertEquals(200, enviar("GET", "/api/soap/cedula.wsdl").getStatus());
        assertEquals(401, enviar("GET", "/api/clientes").getStatus(), "sin sesión y sin perfil académico");
        assertEquals(200, enviar("GET", "/api/estado").getStatus());
        assertEquals(2, pasaron.get());
    }
}
