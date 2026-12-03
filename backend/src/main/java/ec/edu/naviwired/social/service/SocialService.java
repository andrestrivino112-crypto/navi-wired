package ec.edu.naviwired.social.service;
import ec.edu.naviwired.social.repository.SocialRepository;
import ec.edu.naviwired.social.model.*;
import ec.edu.naviwired.shared.exception.Validacion;
import org.springframework.stereotype.Service;
import java.util.*;
@Service
public class SocialService {
    private final SocialRepository repo;
    private final AdjuntosService adjuntos;
    public SocialService(SocialRepository repo,AdjuntosService adjuntos) { this.repo=repo;this.adjuntos=adjuntos; }
    public List<Persona> buscar(Long yo,String buscar) {
        String q=buscar==null?"":buscar.strip().toLowerCase(Locale.ROOT);
        if(q.startsWith("@")) q=q.substring(1);
        // Al abrir Amigos se muestran cuentas reales sin exigir conocer su alias.
        if(q.isEmpty()) return repo.buscar(yo,"");
        if(q.length()<2) return List.of();
        if(q.length()>32 || !q.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("Busca por un alias de 2 a 32 caracteres");
        return repo.buscar(yo,q);
    }
    public List<Amistad> amistades(Long yo) { return repo.amistades(yo); }
    public Amistad solicitar(Long yo,String alias) {
        String a=Validacion.texto(alias,"El alias",33).toLowerCase(Locale.ROOT);
        if(a.startsWith("@")) a=a.substring(1);
        if(!a.matches("[a-z0-9_.-]{3,32}")) throw new IllegalArgumentException("Indica un alias válido");
        return repo.solicitar(yo,a);
    }
    public void responder(Long yo,Long id,String estado) {
        if(estado==null || !Set.of("aceptada","rechazada").contains(estado)) throw new IllegalArgumentException("El estado debe ser aceptada o rechazada");
        repo.responder(yo,id,estado);
    }
    public void quitar(Long yo,Long id) { repo.quitar(yo,id); }
    public void comprobarEnvio(Long yo,Long id) { repo.comprobar(yo,id,true); }
    public List<MensajeDirecto> mensajes(Long yo,Long id,Long antes) { return repo.mensajes(yo,id,antes); }
    public MensajeDirecto texto(Long yo,Long id,String contenido) { return repo.enviar(yo,id,"texto",Validacion.texto(contenido,"El mensaje",4000),null,null,null); }
    public MensajeDirecto foto(Long yo,Long id,byte[] bytes) { return repo.enviar(yo,id,"foto","",adjuntos.foto(bytes),"image/jpeg",null); }
    public MensajeDirecto voz(Long yo,Long id,byte[] bytes) { var voz=adjuntos.voz(bytes);return repo.enviar(yo,id,"voz","",voz.datos(),"audio/mp4",voz.duracionMs()); }
    public MensajeDirecto editar(Long yo,Long id,String texto) { return repo.editar(yo,id,Validacion.texto(texto,"El mensaje",4000)); }
    public void lectura(Long yo,Long id,Long hasta) { if(hasta==null || hasta<1) throw new IllegalArgumentException("Indica un hastaId positivo");repo.lectura(yo,id,hasta); }
    public SocialRepository.Archivo archivo(Long yo,Long id) { return repo.archivo(yo,id); }
}
