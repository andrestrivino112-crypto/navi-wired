package ec.edu.naviwired.chat.bot;
import ec.edu.naviwired.chat.model.Mensaje;
import java.util.List;
import java.util.Map;
public interface ChatBotProvider {
    record Respuesta(String contenido,String proveedor,String aviso) {}
    Respuesta responder(String texto,List<Mensaje> contexto);
    default Respuesta responder(String texto,List<Mensaje> contexto,Map<String,String> memoria) { return responder(texto,contexto); }
    default String modelo() { return ""; }
    String modo();
}
