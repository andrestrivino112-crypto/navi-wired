package ec.edu.naviwired.cliente;

import ec.edu.naviwired.cliente.dto.request.ClienteExternoRequest;
import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.service.ValidadorCliente;
import ec.edu.naviwired.cliente.service.ValidadorClienteImpl;
import ec.edu.naviwired.shared.exception.ValidacionException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.InputStream;
import java.util.Map;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/** El mismo validacion.json lo lee la prueba de JavaScript del simulador: front y back aplican las mismas reglas. */
class ValidadorClienteTest {
    final ValidadorCliente validador = new ValidadorClienteImpl(Validation.buildDefaultValidatorFactory().getValidator());

    static final ClienteRequest BUENO = new ClienteRequest("Ana", "Paz", "ana@x.co", "");

    /** Arma un registro válido salvo por el campo que se prueba. */
    ClienteExternoRequest con(String campo, String valor) {
        return new ClienteExternoRequest(campo.equals("codigoExterno") ? valor : "EXT-1", new ClienteRequest(
                campo.equals("nombre") ? valor : "Ana", campo.equals("apellido") ? valor : "Paz",
                campo.equals("correo") ? valor : "ana@x.co", campo.equals("telefono") ? valor : ""));
    }

    @TestFactory Stream<DynamicTest> fixtureCompartidoConElSimulador() throws Exception {
        JsonNode casos;
        try (InputStream in = getClass().getResourceAsStream("/cliente/validacion.json")) { casos = JsonMapper.builder().build().readTree(in); }
        return casos.valueStream().map(caso -> {
            String campo = caso.get("campo").asString(), valor = caso.get("valor").asString();
            boolean valido = caso.get("valido").asBoolean();
            String nombre = campo + (valido ? " acepta " : " rechaza ") + '"' + (valor.length() > 30 ? valor.substring(0, 30) + "…(" + valor.length() + ")" : valor) + '"';
            return DynamicTest.dynamicTest(nombre, () -> {
                if (valido) assertDoesNotThrow(() -> validador.validarExterno(con(campo, valor)));
                else {
                    var e = assertThrows(ValidacionException.class, () -> validador.validarExterno(con(campo, valor)));
                    assertEquals(java.util.Set.of(campo), e.errores().keySet(), "el error debe quedar en el campo " + campo);
                }
            });
        });
    }

    @Test void normalizaEspaciosMinusculasYTelefonoNulo() {
        var r = validador.validar(new ClienteRequest("  María José ", " Pérez ", "  A@B.CO ", null), null);
        assertEquals(new ClienteRequest("María José", "Pérez", "a@b.co", ""), r);
    }

    @Test void informaTodosLosCamposInvalidosAlaVezConUnMensajePorCampo() {
        var e = assertThrows(ValidacionException.class, () -> validador.validar(new ClienteRequest(" ", "x".repeat(81), "sin-arroba", "abc"), null));
        assertEquals(Map.of("nombre", "El nombre es obligatorio", "apellido", "El apellido admite hasta 80 caracteres",
                "correo", "El formato del correo no es válido",
                "telefono", "Revisa el teléfono. Usa números y, si corresponde, una extensión con ext."), e.errores());
        assertEquals(e.errores().values().iterator().next(), e.getMessage(), "el mensaje general es el primer error");
        assertInstanceOf(IllegalArgumentException.class, e, "los manejadores existentes siguen respondiendo 400");
    }

    @Test void unCorreoVacioDiceQueEsObligatorioNoQueTieneMalFormato() {
        var e = assertThrows(ValidacionException.class, () -> validador.validar(new ClienteRequest("Ana", "Paz", "  ", ""), null));
        assertEquals(Map.of("correo", "El correo es obligatorio"), e.errores());
    }

    @Test void unTelefonoAntiguoSinCambiosNoSeRevalida() {
        var conFormatoViejo = new ClienteRequest("Ana", "Paz", "ana@x.co", "tel: 555");
        assertDoesNotThrow(() -> validador.validar(conFormatoViejo, "tel: 555"));
        assertThrows(ValidacionException.class, () -> validador.validar(conFormatoViejo, "0991112233"));
        assertThrows(ValidacionException.class, () -> validador.validar(new ClienteRequest("Ana", "Paz", "ana@x.co", "1".repeat(21)), "1".repeat(21)), "la longitud siempre se exige");
    }

    @Test void datosNulosYRegistroExternoNuloSonInvalidos() {
        assertThrows(ValidacionException.class, () -> validador.validar(null, null));
        assertThrows(ValidacionException.class, () -> validador.validarExterno(null));
        assertThrows(ValidacionException.class, () -> validador.validarExterno(new ClienteExternoRequest("EXT-1", null)));
    }

    @Test void elCodigoExternoSeNormalizaYSeValida() {
        assertEquals("EXT-1", validador.validarExterno(new ClienteExternoRequest(" EXT-1 ", BUENO)).codigoExterno());
        assertThrows(ValidacionException.class, () -> validador.validarExterno(new ClienteExternoRequest(null, BUENO)));
    }
}
