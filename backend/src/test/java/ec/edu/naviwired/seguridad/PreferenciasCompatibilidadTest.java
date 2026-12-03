package ec.edu.naviwired.seguridad;

import ec.edu.naviwired.seguridad.model.Preferencias;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class PreferenciasCompatibilidadTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test void leePreferenciasAntiguasSinReescribirLasCuentas() {
        var p = mapper.readValue("{\"crt\":8,\"sonido\":false,\"acento\":\"violeta\"}", Preferencias.class);
        assertEquals(8, p.crt());
        assertEquals("violeta", p.acento());
        assertTrue(p.animaciones());
    }

    @Test void conservaLaEleccionExplicitaDePausarAnimaciones() {
        var p = new Preferencias(0, false, "azul", false);
        var guardado = mapper.readValue(mapper.writeValueAsString(p), Preferencias.class);
        assertFalse(guardado.animaciones());
    }
}
