package ec.edu.naviwired.publicacion.service;
import ec.edu.naviwired.publicacion.model.Publicacion;
import ec.edu.naviwired.publicacion.repository.PublicacionRepository;
import ec.edu.naviwired.shared.exception.*;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class PublicacionService {
    private final PublicacionRepository repo;
    public PublicacionService(PublicacionRepository repo) { this.repo=repo; }
    public List<Publicacion> recientes(Long usuario) { return repo.recientes(usuario); }
    public Publicacion crear(Long usuario,String texto) { return obtener(repo.crear(usuario,validar(texto)),usuario); }
    public Publicacion actualizar(Long usuario,Long id,String texto) {
        propio(usuario,id);
        if(!repo.actualizar(id,usuario,validar(texto))) throw new NoEncontradoException("Publicación no encontrada");
        return obtener(id,usuario);
    }
    public void eliminar(Long usuario,Long id) {
        propio(usuario,id);
        if(!repo.eliminar(id,usuario)) throw new NoEncontradoException("Publicación no encontrada");
    }
    public Publicacion reaccionar(Long usuario,Long id,String tipo) {
        if(tipo!=null && !tipo.equals("like") && !tipo.equals("dislike"))
            throw new IllegalArgumentException("La reacción debe ser like, dislike o null para quitarla");
        return repo.reaccionar(id,usuario,tipo).orElseThrow(()->new NoEncontradoException("Publicación no encontrada"));
    }
    private Publicacion obtener(Long id,Long lector) { return repo.findById(id,lector).orElseThrow(()->new NoEncontradoException("Publicación no encontrada")); }
    private void propio(Long usuario,Long id) { if(!obtener(id,usuario).usuarioId().equals(usuario)) throw new PermisoException("Solo puede modificar sus propias publicaciones"); }
    private String validar(String texto) { return Validacion.texto(texto,"El mensaje",1200); }
}
