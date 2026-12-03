package ec.edu.naviwired.cliente.repository;
import ec.edu.naviwired.cliente.model.Cliente;
import java.util.List;
import java.util.Optional;

public interface ClienteRepository {
    List<Cliente> findAll();
    Optional<Cliente> findById(Long id);
    boolean existsByCorreo(String correo);
    boolean existsByCorreoAndIdNot(String correo, Long id);
    Cliente save(Cliente cliente);
    boolean update(Cliente cliente);
    boolean deleteById(Long id);
}
