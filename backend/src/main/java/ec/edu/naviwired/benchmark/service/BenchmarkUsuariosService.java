package ec.edu.naviwired.benchmark.service;

import ec.edu.naviwired.benchmark.dto.request.BenchmarkUsuariosRequest;
import ec.edu.naviwired.benchmark.dto.response.BenchmarkUsuariosResponse;
import ec.edu.naviwired.social.service.ConsultaPersonasService;
import ec.edu.naviwired.social.mapper.SocialDtoMapper;
import org.springframework.stereotype.Service;

@Service
public class BenchmarkUsuariosService {
    private final ConsultaPersonasService consultas;
    public BenchmarkUsuariosService(ConsultaPersonasService consultas) { this.consultas=consultas; }
    public BenchmarkUsuariosResponse consultar(Long lector, BenchmarkUsuariosRequest request) {
        var pagina=consultas.consultar(lector,request.consulta());
        return new BenchmarkUsuariosResponse(pagina.elementos().stream().map(SocialDtoMapper::toResponse).toList(),
                pagina.total(),pagina.pagina(),pagina.tamano());
    }
}
