package ec.edu.naviwired.cliente.service;
import ec.edu.naviwired.cliente.dto.request.ClienteConsultaRequest;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.shared.dto.response.PaginaResponse;

/** Listado paginado de clientes con búsqueda, orden y filtro por origen (lecturas dinámicas con MyBatis). */
public interface ConsultaClientesService {
    PaginaResponse<Cliente> consultar(ClienteConsultaRequest consulta);
}
