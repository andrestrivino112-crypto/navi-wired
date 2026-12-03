package ec.edu.naviwired.seguridad.repository;
import ec.edu.naviwired.seguridad.model.Usuario;
import java.util.Optional;

public interface UsuarioRepository {
    Optional<Usuario> findByCorreo(String correo);
    Optional<Usuario> findById(Long id);
    Usuario crear(String alias, String correo, String hash);
    boolean descripcion(Long id, String descripcion);
    boolean preferencias(Long id, String preferencias);
}
