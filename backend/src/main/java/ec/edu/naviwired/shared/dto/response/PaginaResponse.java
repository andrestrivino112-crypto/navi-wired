package ec.edu.naviwired.shared.dto.response;
import java.util.List;
public record PaginaResponse<T>(List<T> elementos,long total,int pagina,int tamano) {
    public long totalPaginas() { return total/tamano+(total%tamano==0?0:1); }
    public boolean haySiguiente() { return pagina<totalPaginas(); }
}
