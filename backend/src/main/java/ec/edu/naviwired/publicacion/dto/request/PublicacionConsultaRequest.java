package ec.edu.naviwired.publicacion.dto.request;
import ec.edu.naviwired.shared.dto.request.PaginacionRequest;
import ec.edu.naviwired.shared.http.ParametrosConsulta;
import java.util.Locale;
import java.util.Set;
public record PublicacionConsultaRequest(String buscar,Long autorId,String reaccion,String orden,String direccion,PaginacionRequest paginacion) {
    public static PublicacionConsultaRequest desde(ParametrosConsulta p) {
        return new PublicacionConsultaRequest(p.texto("buscar",120).toLowerCase(Locale.ROOT),p.idOpcional("autorId"),
            p.opcion("reaccion","todas",Set.of("todas","like","dislike","sin-reaccion")),
            p.opcion("orden","id",Set.of("id","likes","dislikes")),
            p.opcion("direccion","desc",Set.of("asc","desc")),p.paginacion(10));
    }
}
