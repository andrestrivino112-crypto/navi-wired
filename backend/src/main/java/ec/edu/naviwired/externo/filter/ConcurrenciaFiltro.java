package ec.edu.naviwired.externo.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.Semaphore;

/** Tercer control: solo N lotes a la vez; el resto recibe 503 con Retry-After y reintenta. Así el resto de la API conserva sus conexiones. */
public class ConcurrenciaFiltro implements Filter {
    private final Semaphore permisos;

    public ConcurrenciaFiltro(int permisos) { this.permisos = new Semaphore(permisos); }

    @Override public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        HttpServletResponse res = (HttpServletResponse) response;
        if (!permisos.tryAcquire()) {
            res.setHeader("Retry-After", "1");
            FaultSoap.responder(res, 503, "Server", "El servicio está procesando otros lotes. Reintente en un segundo", "<codigo>OCUPADO</codigo>");
            return;
        }
        try { chain.doFilter(request, response); }
        finally { permisos.release(); }
    }
}
