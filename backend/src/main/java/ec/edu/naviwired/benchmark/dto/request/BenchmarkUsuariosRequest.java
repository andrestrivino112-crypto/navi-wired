package ec.edu.naviwired.benchmark.dto.request;

import ec.edu.naviwired.shared.http.ParametrosConsulta;
import ec.edu.naviwired.social.dto.request.PersonaConsultaRequest;

/** Ambas presentaciones interpretan exactamente los mismos filtros y límites. */
public record BenchmarkUsuariosRequest(PersonaConsultaRequest consulta) {
    public static BenchmarkUsuariosRequest desde(ParametrosConsulta parametros) {
        return new BenchmarkUsuariosRequest(PersonaConsultaRequest.desde(parametros));
    }
}
