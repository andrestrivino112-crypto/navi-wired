package ec.edu.naviwired.benchmark.dto.response;

import ec.edu.naviwired.social.dto.response.PersonaResponse;
import java.util.List;

/** Únicamente los datos públicos que ya se muestran en Amigos. */
public record BenchmarkUsuariosResponse(List<PersonaResponse> elementos, long total, int pagina, int tamano) {}
