package ec.edu.naviwired.chat.repository;
import ec.edu.naviwired.chat.model.Mensaje;
import ec.edu.naviwired.chat.bot.ChatBotProvider.Respuesta;
import java.util.List;
import java.util.Map;
public interface ChatRepository {
    List<Mensaje> historial(Long usuario,int limite);
    List<Mensaje> guardarIntercambio(Long usuario,String texto,Respuesta respuesta);
    Map<String,String> memoria(Long usuario);
    List<Mensaje> guardarIntercambio(Long usuario,String texto,Respuesta respuesta,Map<String,String> memoria);
    void borrar(Long usuario);
}
