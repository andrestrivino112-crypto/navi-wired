package ec.edu.naviwired.externo.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** Segundo control: el tamaño se conoce por Content-Length y no pasa de 2 MiB (413 si no), así un lote rechazado no consume memoria. */
public class TamanoFiltro implements Filter {
    public static final int MAX_CUERPO = 2 * 1024 * 1024;

    @Override public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        long longitud = ((HttpServletRequest) request).getContentLengthLong();
        if (longitud < 0 || longitud > MAX_CUERPO) {
            FaultSoap.responder((HttpServletResponse) response, 413, "Client", "Envíe un mensaje SOAP de hasta 2 MiB con Content-Length conocido", "");
            return;
        }
        chain.doFilter(request, response);
    }
}
