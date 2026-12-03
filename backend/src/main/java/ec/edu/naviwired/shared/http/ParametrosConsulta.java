package ec.edu.naviwired.shared.http;
import ec.edu.naviwired.shared.dto.request.PaginacionRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Set;

/** Convierte parámetros HTTP en valores acotados; nunca produce fragmentos SQL. */
public final class ParametrosConsulta {
    private final HttpServletRequest request;
    public ParametrosConsulta(HttpServletRequest request) { this.request=request; }
    public boolean tiene(String... nombres) {
        for(String nombre:nombres) if(request.getParameterMap().containsKey(nombre)) return true;
        return false;
    }
    private String valor(String nombre) {
        String[] valores=request.getParameterValues(nombre);
        if(valores==null) return null;
        if(valores.length!=1) throw new IllegalArgumentException("No repitas el parámetro "+nombre);
        return valores[0];
    }
    public String texto(String nombre,int maximo) {
        String value=valor(nombre);
        if(value==null) return "";
        value=value.strip();
        if(value.length()>maximo) throw new IllegalArgumentException(nombre+" supera "+maximo+" caracteres");
        return value;
    }
    public String opcion(String nombre,String predeterminado,Set<String> permitidas) {
        String value=texto(nombre,40).toLowerCase(Locale.ROOT);
        if(value.isEmpty()) return predeterminado;
        if(!permitidas.contains(value)) throw new IllegalArgumentException(nombre+" admite: "+String.join(", ",permitidas));
        return value;
    }
    public int entero(String nombre,int predeterminado) {
        String value=valor(nombre);
        if(value==null) return predeterminado;
        try {
            if(!value.matches("[0-9]+")) throw new NumberFormatException();
            return Integer.parseInt(value);
        } catch(NumberFormatException e) { throw new IllegalArgumentException(nombre+" debe ser un entero positivo"); }
    }
    public Long idOpcional(String nombre) {
        String value=valor(nombre);
        if(value==null || value.isBlank()) return null;
        try {
            if(!value.matches("[0-9]+")) throw new NumberFormatException();
            long id=Long.parseLong(value);
            if(id<1) throw new NumberFormatException();
            return id;
        } catch(NumberFormatException e) { throw new IllegalArgumentException(nombre+" debe ser un id positivo"); }
    }
    public PaginacionRequest paginacion(int tamano) { return new PaginacionRequest(entero("pagina",1),entero("tamano",tamano)); }
}
