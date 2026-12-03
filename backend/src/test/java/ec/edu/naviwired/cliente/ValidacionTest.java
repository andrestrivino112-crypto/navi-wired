package ec.edu.naviwired.cliente;
import ec.edu.naviwired.shared.exception.Validacion;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ValidacionTest {
    @Test void normalizaSinDependerDelIdiomaDelSistema() { assertEquals("maria@mail.com",Validacion.correo("  Maria@Mail.com  ")); }
    @Test void eliminaEspaciosExteriores() { assertEquals("María José",Validacion.texto("  María José  ","El nombre",80)); }
    @Test void telefonoNuloEsCadenaVacia() { assertEquals("",Validacion.opcional(null,"El teléfono",20)); }
    @Test void rechazaCorreoInvalido() { assertThrows(IllegalArgumentException.class,()->Validacion.correo("sinarroba")); }
    @Test void respetaLongitudes() { assertThrows(IllegalArgumentException.class,()->Validacion.texto("a".repeat(81),"El nombre",80)); }
    @Test void rechazaSoloEspacios() { assertThrows(IllegalArgumentException.class,()->Validacion.texto("  ","El nombre",80)); }
}
