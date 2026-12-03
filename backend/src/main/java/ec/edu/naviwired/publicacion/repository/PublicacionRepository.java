package ec.edu.naviwired.publicacion.repository;
import ec.edu.naviwired.publicacion.model.Publicacion;
import java.util.*;
public interface PublicacionRepository {
    List<Publicacion> recientes(Long lector);
    Optional<Publicacion> findById(Long id,Long lector);
    Long crear(Long usuarioId,String contenido);
    Optional<Publicacion> reaccionar(Long id,Long usuario,String tipo);
    boolean actualizar(Long id,Long autor,String contenido);
    boolean eliminar(Long id,Long autor);
}
