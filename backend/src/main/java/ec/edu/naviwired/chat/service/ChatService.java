package ec.edu.naviwired.chat.service;
import ec.edu.naviwired.chat.bot.ChatBotProvider;
import ec.edu.naviwired.chat.model.Mensaje;
import ec.edu.naviwired.chat.repository.ChatRepository;
import ec.edu.naviwired.shared.exception.*;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.Semaphore;

@Service
public class ChatService {
    private final ChatRepository repo;
    private final ChatBotProvider provider;
    // Cantidad fija de cerrojos: no crece con el número de usuarios.
    private final Semaphore[] turnos=new Semaphore[64];
    public ChatService(ChatRepository repo,ChatBotProvider provider) {
        this.repo=repo;this.provider=provider;Arrays.setAll(turnos,i->new Semaphore(1));
    }
    public String modelo() { return provider.modelo(); }
    public Map<String,String> memoria(Long usuario) { return repo.memoria(usuario); }
    public void borrar(Long usuario) {
        Semaphore turno=turnos[Math.floorMod(usuario.hashCode(),turnos.length)];
        if(!turno.tryAcquire()) throw new ConflictoException("Espere a que Echo termine de responder");
        try { repo.borrar(usuario); } finally { turno.release(); }
    }
    public String modo() { return provider.modo(); }
    public List<Mensaje> historial(Long usuario) { return repo.historial(usuario,80); }
    public List<Mensaje> enviar(Long usuario,String contenido) {
        String texto=Validacion.texto(contenido,"El mensaje",4000);
        Semaphore turno=turnos[Math.floorMod(usuario.hashCode(),turnos.length)];
        if(!turno.tryAcquire()) throw new ConflictoException("Espere a que Echo termine de responder");
        try {
            Map<String,String> memoria=MemoriaConversacion.actualizar(repo.memoria(usuario),texto);
            List<Mensaje> contexto=repo.historial(usuario,16);
            // Presupuesto adicional en caracteres para no desbordar la ventana del modelo pequeño.
            int total=texto.length();
            int inicio=contexto.size();
            while(inicio>0 && total+contexto.get(inicio-1).contenido().length()<=10000) total+=contexto.get(--inicio).contenido().length();
            return repo.guardarIntercambio(usuario,texto,provider.responder(texto,contexto.subList(inicio,contexto.size()),memoria),memoria);
        }
        finally { turno.release(); }
    }
}
