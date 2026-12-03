package ec.edu.naviwired.publicacion.service;
import ec.edu.naviwired.publicacion.dto.request.PublicacionConsultaRequest;
import ec.edu.naviwired.publicacion.mapper.PublicacionConsultaMapper;
import ec.edu.naviwired.publicacion.model.Publicacion;
import ec.edu.naviwired.shared.dto.response.PaginaResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
@Service
public class ConsultaPublicacionesService {
    private final PublicacionConsultaMapper mapper;
    public ConsultaPublicacionesService(PublicacionConsultaMapper mapper) { this.mapper=mapper; }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PaginaResponse<Publicacion> consultar(Long lector,PublicacionConsultaRequest consulta) {
        long total=mapper.contar(lector,consulta);
        var elementos=mapper.listar(lector,consulta);
        return new PaginaResponse<>(elementos,total,consulta.paginacion().pagina(),consulta.paginacion().tamano());
    }
}
