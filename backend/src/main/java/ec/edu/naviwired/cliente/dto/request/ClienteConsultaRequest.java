package ec.edu.naviwired.cliente.dto.request;
import ec.edu.naviwired.shared.dto.request.PaginacionRequest;
import ec.edu.naviwired.shared.http.ParametrosConsulta;
import java.util.Locale;
import java.util.Set;
public record ClienteConsultaRequest(String buscar,String campo,String orden,String direccion,String origen,PaginacionRequest paginacion) {
    public static ClienteConsultaRequest desde(ParametrosConsulta p) {
        return new ClienteConsultaRequest(p.texto("buscar",120).toLowerCase(Locale.ROOT),
            p.opcion("campo","todos",Set.of("todos","nombre","apellido","correo","telefono")),
            p.opcion("orden","id",Set.of("id","nombre","apellido","correo")),
            p.opcion("direccion","asc",Set.of("asc","desc")),
            p.texto("origen",30).toUpperCase(Locale.ROOT),p.paginacion(20));
    }
}
