package ec.edu.naviwired.social.service;
import ec.edu.naviwired.social.dto.request.PersonaConsultaRequest;
import ec.edu.naviwired.social.mapper.PersonaConsultaMapper;
import ec.edu.naviwired.social.model.Persona;
import ec.edu.naviwired.shared.dto.response.PaginaResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
@Service
public class ConsultaPersonasService {
    private final PersonaConsultaMapper mapper;
    public ConsultaPersonasService(PersonaConsultaMapper mapper) { this.mapper=mapper; }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PaginaResponse<Persona> consultar(Long lector,PersonaConsultaRequest consulta) {
        long total=mapper.contar(lector,consulta);
        var elementos=mapper.listar(lector,consulta);
        return new PaginaResponse<>(elementos,total,consulta.paginacion().pagina(),consulta.paginacion().tamano());
    }
}
