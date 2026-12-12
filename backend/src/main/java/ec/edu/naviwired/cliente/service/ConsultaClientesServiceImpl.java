package ec.edu.naviwired.cliente.service;
import ec.edu.naviwired.cliente.dto.request.ClienteConsultaRequest;
import ec.edu.naviwired.cliente.mapper.ClienteConsultaMapper;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.shared.dto.response.PaginaResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
@Service
public class ConsultaClientesServiceImpl implements ConsultaClientesService {
    private final ClienteConsultaMapper mapper;
    public ConsultaClientesServiceImpl(ClienteConsultaMapper mapper) { this.mapper=mapper; }
    @Override @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PaginaResponse<Cliente> consultar(ClienteConsultaRequest consulta) {
        long total=mapper.contar(consulta);
        var elementos=mapper.listar(consulta);
        return new PaginaResponse<>(elementos,total,consulta.paginacion().pagina(),consulta.paginacion().tamano());
    }
}
