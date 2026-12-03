package ec.edu.naviwired.seguridad;

import ec.edu.naviwired.seguridad.service.CedulaService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class CedulaServiceTest {
    private final CedulaService cedulas = new CedulaService();

    // Números construidos para cubrir los límites de provincia, las sumas bajas y el residuo cero.
    @ParameterizedTest
    @ValueSource(strings = {"0100000009", "2400000002", "1800000000", "0150000008"})
    void aceptaSegunElAlgoritmoDelTaller(String numero) {
        assertTrue(cedulas.verificar(numero).isPresent());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"0000000000", "2500000001", "0100000008", "100000009", "01000000090",
            "01000000a9", "０１０００００００９", "0100000009 "})
    void rechazaFormatoProvinciaOVerificadorIncorrectos(String numero) {
        assertTrue(cedulas.verificar(numero).isEmpty());
    }
}
