package ec.edu.naviwired.shared;

import ec.edu.naviwired.shared.exception.ConflictoException;
import ec.edu.naviwired.shared.exception.ValidacionException;
import ec.edu.naviwired.shared.http.JsonHttp;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** El manejador global de errores de los Servlets responde siempre un ApiError; con errores por campo cuando los hay. */
class JsonHttpTest {
    final JsonMapper mapper = JsonMapper.builder().build();
    final JsonHttp json = new JsonHttp(mapper);

    JsonNode cuerpo(MockHttpServletResponse res) throws Exception { return mapper.readTree(res.getContentAsString()); }

    @Test void validacionResponde400ConLosErroresPorCampo() throws Exception {
        var res = new MockHttpServletResponse();
        Map<String, String> errores = new LinkedHashMap<>();
        errores.put("nombre", "El nombre es obligatorio");
        errores.put("correo", "El formato del correo no es válido");
        json.atender(res, () -> { throw new ValidacionException(errores); });
        assertEquals(400, res.getStatus());
        var cuerpo = cuerpo(res);
        assertEquals("El nombre es obligatorio", cuerpo.get("mensaje").asString());
        assertEquals("El formato del correo no es válido", cuerpo.get("errores").get("correo").asString());
        assertEquals("El nombre es obligatorio", cuerpo.get("errores").get("nombre").asString());
    }

    @Test void otrosErroresConservanSuFormatoSinElCampoErrores() throws Exception {
        var res = new MockHttpServletResponse();
        json.atender(res, () -> { throw new IllegalArgumentException("El id debe ser un número"); });
        assertEquals(400, res.getStatus());
        assertEquals("{\"mensaje\":\"El id debe ser un número\"}", res.getContentAsString());
        var conflicto = new MockHttpServletResponse();
        json.atender(conflicto, () -> { throw new ConflictoException("Ya existe"); });
        assertEquals(409, conflicto.getStatus());
        assertFalse(cuerpo(conflicto).has("errores"));
    }

    @Test void unaValidacionSinErroresNoSePuedeCrear() {
        assertThrows(IllegalArgumentException.class, () -> new ValidacionException(Map.of()));
    }
}
