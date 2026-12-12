package ec.edu.naviwired.cliente;

import ec.edu.naviwired.cliente.dto.request.ClienteExternoRequest;
import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.service.ClasificadorLote;
import ec.edu.naviwired.cliente.service.ValidadorClienteImpl;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

/** Separa un lote en válidos, repetidos e inválidos usando las reglas reales del validador compartido. */
class ClasificadorLoteTest {
    final ClasificadorLote clasificador = new ClasificadorLote(new ValidadorClienteImpl(Validation.buildDefaultValidatorFactory().getValidator()));

    static ClienteExternoRequest reg(String codigo, String correo) { return new ClienteExternoRequest(codigo, new ClienteRequest("Ana", "Paz", correo, "")); }

    @Test void separaValidosRepetidosEInvalidosConPosicionDesdeUno() {
        var lote = clasificador.clasificar(Arrays.asList(reg("A", "a@x.co"), reg("B", "malo"), reg("A", "a@x.co"), null, reg("C", "c@x.co")));
        assertEquals(List.of(1, 5), lote.validos().stream().map(v -> v.posicion()).toList());
        assertEquals(1, lote.repetidos());
        assertEquals(2, lote.invalidos());
        assertEquals(List.of(2, 4), lote.detalle().stream().map(r -> r.posicion()).toList());
        assertEquals("B", lote.detalle().get(0).codigoExterno());
        assertTrue(lote.detalle().get(0).motivo().contains("correo"), lote.detalle().get(0).motivo());
        assertNull(lote.detalle().get(1).codigoExterno(), "un registro nulo no tiene código");
    }

    @Test void elDetalleTopaEnVeinteAunqueElConteoEsCompleto() {
        var todosMalos = IntStream.range(0, 50).mapToObj(i -> reg("E" + i, "malo")).toList();
        var lote = clasificador.clasificar(todosMalos);
        assertEquals(50, lote.invalidos());
        assertEquals(ClasificadorLote.MAX_DETALLE, lote.detalle().size());
        assertTrue(lote.validos().isEmpty());
    }

    @Test void losValidosLlevanSusDatosNormalizados() {
        var lote = clasificador.clasificar(List.of(new ClienteExternoRequest(" X-1 ", new ClienteRequest(" Ana ", "Paz", " A@X.CO ", null))));
        var datos = lote.validos().get(0).datos();
        assertEquals("X-1", datos.codigoExterno());
        assertEquals(new ClienteRequest("Ana", "Paz", "a@x.co", ""), datos.datos());
    }
}
