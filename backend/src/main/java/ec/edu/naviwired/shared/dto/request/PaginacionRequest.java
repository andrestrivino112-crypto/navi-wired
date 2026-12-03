package ec.edu.naviwired.shared.dto.request;
public record PaginacionRequest(int pagina,int tamano) {
    public PaginacionRequest {
        if(pagina<1 || pagina>1_000_000) throw new IllegalArgumentException("pagina debe estar entre 1 y 1000000");
        if(tamano<1 || tamano>100) throw new IllegalArgumentException("tamano debe estar entre 1 y 100");
    }
    public long desplazamiento() { return (long)(pagina-1)*tamano; }
}
