package ec.edu.naviwired.shared.service;
import ec.edu.naviwired.shared.repository.EstadoRepository;
import ec.edu.naviwired.shared.dto.response.EstadoResponse;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
@Service
public class EstadoService {
    private final EstadoRepository repo;
    private final boolean academico;
    public EstadoService(EstadoRepository repo,@Value("${navi.academico:false}") boolean academico) { this.repo=repo;this.academico=academico; }
    public EstadoResponse obtener() { return new EstadoResponse(repo.disponible(),academico?"academico":"normal"); }
}
