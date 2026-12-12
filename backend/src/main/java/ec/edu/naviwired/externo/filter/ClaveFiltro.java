package ec.edu.naviwired.externo.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Primer control de POST /api/soap/externo: la cabecera X-Api-Key debe coincidir con la clave configurada (401 si no). */
public class ClaveFiltro implements Filter {
    private final byte[] clave;

    public ClaveFiltro(String claveEsperada) { this.clave = claveEsperada.getBytes(StandardCharsets.UTF_8); }

    @Override public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        String recibida = ((HttpServletRequest) request).getHeader("X-Api-Key");
        if (recibida == null || !MessageDigest.isEqual(clave, recibida.getBytes(StandardCharsets.UTF_8))) {
            FaultSoap.responder((HttpServletResponse) response, 401, "Client", "Clave del sistema externo ausente o incorrecta", "");
            return;
        }
        chain.doFilter(request, response);
    }
}
