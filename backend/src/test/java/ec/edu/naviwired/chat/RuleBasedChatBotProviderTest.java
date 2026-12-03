package ec.edu.naviwired.chat;
import ec.edu.naviwired.chat.bot.RuleBasedChatBotProvider;
import ec.edu.naviwired.chat.model.Mensaje;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RuleBasedChatBotProviderTest {
    private final RuleBasedChatBotProvider bot=new RuleBasedChatBotProvider();
    @Test void seIdentificaComoReglas() { var r=bot.responder("hola",List.of());assertEquals("reglas",r.proveedor());assertTrue(r.contenido().contains("bot de reglas")); }
    @Test void ayudaEnEspanol() { assertTrue(bot.responder("ayuda",List.of()).contenido().contains("Contactos")); }
    @Test void usaSoloContextoEntregado() {
        var contexto=List.of(new Mensaje(1L,"user","Me llamo Mara","usuario","",""));
        assertTrue(bot.responder("¿cómo me llamo?",contexto).contenido().contains("Mara"));
        assertFalse(bot.responder("¿cómo me llamo?",List.of()).contenido().contains("Mara"));
    }
    @Test void noAfirmaConsciencia() { assertTrue(bot.responder("quién eres",List.of()).contenido().contains("No soy consciente")); }
}
