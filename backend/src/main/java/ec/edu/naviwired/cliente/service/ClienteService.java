package ec.edu.naviwired.cliente.service;

import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.repository.ClienteRepository;
import ec.edu.naviwired.shared.exception.Validacion;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class ClienteService {
    private final ClienteRepository repository;
    public ClienteService(ClienteRepository repository) { this.repository = repository; }
    public List<Cliente> listarClientes() { return repository.findAll(); }
    public Cliente obtenerCliente(Long id) { return repository.findById(id).orElseThrow(() -> noExiste(id)); }
    public Cliente registrarCliente(ClienteRequest datos) {
        Cliente c = validar(datos, null);
        if (repository.existsByCorreo(c.correo())) throw new ClienteDuplicadoException("Ya existe un cliente con ese correo");
        return repository.save(c);
    }
    public Cliente actualizarCliente(Long id, ClienteRequest datos) {
        Cliente anterior = obtenerCliente(id);
        Cliente c = validar(datos, anterior.telefono());
        if (repository.existsByCorreoAndIdNot(c.correo(), id)) throw new ClienteDuplicadoException("Ya existe otro cliente con ese correo");
        Cliente actualizado = new Cliente(id, c.nombre(), c.apellido(), c.correo(), c.telefono());
        if (!repository.update(actualizado)) throw noExiste(id);
        return actualizado;
    }
    public void eliminarCliente(Long id) { if (!repository.deleteById(id)) throw noExiste(id); }
    private ClienteNoEncontradoException noExiste(Long id) { return new ClienteNoEncontradoException("No existe un cliente con id " + id); }
    private Cliente validar(ClienteRequest d, String telefonoAnterior) {
        if (d == null) throw new IllegalArgumentException("Los datos del cliente son obligatorios");
        String telefono = Validacion.opcional(d.telefono(), "El teléfono", 20);
        if (!telefono.isEmpty() && !telefono.equals(telefonoAnterior)
                && !telefono.matches("(?i)\\+?[ ().-]*[0-9][0-9 ().-]*(?:(?:ext\\.?|x) *[0-9]+)?"))
            throw new IllegalArgumentException("Revisa el teléfono. Usa números y, si corresponde, una extensión con ext.");
        return new Cliente(null, Validacion.texto(d.nombre(), "El nombre", 80), Validacion.texto(d.apellido(), "El apellido", 80), Validacion.correo(d.correo()), telefono);
    }
}
