package ec.edu.naviwired.shared.http;
import ec.edu.naviwired.shared.dto.response.PaginaResponse;
import jakarta.servlet.http.HttpServletResponse;
public final class PaginacionHttp {
    private PaginacionHttp() {}
    public static void aplicar(HttpServletResponse response,PaginaResponse<?> pagina) {
        response.setHeader("X-Total-Resultados",String.valueOf(pagina.total()));
        response.setHeader("X-Pagina",String.valueOf(pagina.pagina()));
        response.setHeader("X-Tamano-Pagina",String.valueOf(pagina.tamano()));
        response.setHeader("X-Total-Paginas",String.valueOf(pagina.totalPaginas()));
        response.setHeader("X-Hay-Siguiente",String.valueOf(pagina.haySiguiente()));
    }
}
