package ec.edu.naviwired.cliente.mapper;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.dto.response.ClienteResponse;
public final class ClienteDtoMapper {
    private ClienteDtoMapper() {}
    public static ClienteResponse toResponse(Cliente value) {
        return new ClienteResponse(value.id(), value.nombre(), value.apellido(), value.correo(), value.telefono());
    }
}
