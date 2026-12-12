package ec.edu.naviwired.cliente.repository;
import ec.edu.naviwired.cliente.model.Cliente;
import java.util.List;
import java.util.Optional;

/** CRUD de clientes. Los clientes se devuelven siempre con su origen (JOIN con la tabla relacionada). */
public interface ClienteRepository {
    /** Como máximo {@code limite} clientes, por id. */
    List<Cliente> findAll(int limite);
    long count();
    Optional<Cliente> findById(Long id);
    boolean existsByCorreo(String correo);
    boolean existsByCorreoAndIdNot(String correo, Long id);
    /** Inserta y devuelve la fila guardada, con su id y el nombre de su origen. */
    Cliente save(Cliente cliente);
    /** Cambia nombre, apellido, correo y teléfono; el origen no se edita. */
    boolean update(Cliente cliente);
    boolean deleteById(Long id);
}
