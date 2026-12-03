package ec.edu.naviwired.social.dto.request;
import ec.edu.naviwired.shared.dto.request.PaginacionRequest;
import ec.edu.naviwired.shared.http.ParametrosConsulta;
import java.util.Locale;
import java.util.Set;
public record PersonaConsultaRequest(String buscar,String orden,String direccion,PaginacionRequest paginacion) {
    public static PersonaConsultaRequest desde(ParametrosConsulta p) {
        String buscar=p.texto("buscar",33).replaceFirst("^@","").toLowerCase(Locale.ROOT);
        if(buscar.length()==1 || buscar.length()>32) throw new IllegalArgumentException("Busca al menos dos caracteres del alias");
        return new PersonaConsultaRequest(buscar,p.opcion("orden","alias",Set.of("id","alias")),
            p.opcion("direccion","asc",Set.of("asc","desc")),p.paginacion(12));
    }
}
