package ec.edu.naviwired.cliente.mapper;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.model.Origen;
import ec.edu.naviwired.cliente.dto.response.ClienteResponse;
import ec.edu.naviwired.cliente.dto.response.OrigenResponse;
public final class ClienteDtoMapper {
    private ClienteDtoMapper() {}
    public static ClienteResponse toResponse(Cliente value) {
        return new ClienteResponse(value.id(), value.nombre(), value.apellido(), value.correo(), value.telefono(), value.origen(), value.origenNombre(), value.codigoExterno());
    }
    public static OrigenResponse toResponse(Origen value) { return new OrigenResponse(value.codigo(), value.nombre(), value.tipo()); }
}
