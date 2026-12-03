package ec.edu.naviwired.chat;
import ec.edu.naviwired.chat.service.MemoriaConversacion;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
class MemoriaConversacionTest {
    @Test void recuerdaDeclaracionesExplicitasYActualizaSoloLoCompartido() {
        var memoria=MemoriaConversacion.actualizar(Map.of(),"Me llamo Ángela. Estudio ingeniería. Me gusta la música. Quiero aprender JDBC.");
        assertEquals(Map.of("nombre","Ángela","estudios","ingeniería","intereses","la música","objetivo","JDBC"),memoria);
        var actualizado=MemoriaConversacion.actualizar(memoria,"Mi nombre es Ana.");
        assertEquals("Ana",actualizado.get("nombre"));assertEquals("ingeniería",actualizado.get("estudios"));assertEquals("Ángela",memoria.get("nombre"));
    }
    @Test void preguntasYMensajesGenericosNoSeVuelvenHechos() {
        assertTrue(MemoriaConversacion.actualizar(Map.of(),"¿Cómo me llamo? ¿Qué puedes hacer? Hola.").isEmpty());
        var previo=Map.of("nombre","Aster","estudios","ingeniería");
        assertEquals(previo,MemoriaConversacion.actualizar(previo,"¿Cómo me llamo y qué estudio?"));
        assertEquals(previo,MemoriaConversacion.actualizar(previo,"Como me llamo y que estudio"));
        assertEquals(previo,MemoriaConversacion.actualizar(Map.of(),"Me llamo Aster y estudio ingeniería."));
    }
}
