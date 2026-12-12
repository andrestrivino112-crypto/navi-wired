package ec.edu.naviwired.seguridad.filter;

import ec.edu.naviwired.shared.http.JsonHttp;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.net.URI;
import java.util.Set;

public class SeguridadFilter implements Filter {
    private final JsonHttp json;
    private final boolean academico;
    public SeguridadFilter(JsonHttp json, boolean academico) { this.json=json; this.academico=academico; }
    @Override public void doFilter(ServletRequest request,ServletResponse response,FilterChain chain) throws IOException, ServletException {
        HttpServletRequest req=(HttpServletRequest)request;
        HttpServletResponse res=(HttpServletResponse)response;
        res.setHeader("X-Content-Type-Options","nosniff");
        res.setHeader("X-Frame-Options","DENY");
        res.setHeader("Referrer-Policy","same-origin");
        res.setHeader("Content-Security-Policy","default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' blob:; connect-src 'self'; media-src 'self' blob:; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
        String ruta=req.getRequestURI().substring(req.getContextPath().length());
        if(!ruta.startsWith("/api/")) { chain.doFilter(req,res); return; }
        res.setHeader("Cache-Control","no-store");
        // Sistema externo simulado: sin sesión ni CSRF; ExternoFiltro autentica con X-Api-Key y acota el cuerpo.
        if ((ruta.equals("/api/soap/externo") && req.getMethod().equals("POST"))
                || (ruta.equals("/api/soap/externo.wsdl") && req.getMethod().equals("GET"))) { chain.doFilter(req,res); return; }
        boolean lectura=Set.of("GET","HEAD","OPTIONS").contains(req.getMethod());
        boolean local=Set.of("127.0.0.1","::1","0:0:0:0:0:0:0:1").contains(req.getRemoteAddr());
        boolean clientes=ruta.equals("/api/clientes") || ruta.startsWith("/api/clientes/");
        if(academico && clientes && local) { chain.doFilter(req,res); return; }
        boolean publica=(ruta.equals("/api/auth/sesion") && req.getMethod().equals("GET"))
                || (ruta.equals("/api/soap/cedula.wsdl") && req.getMethod().equals("GET"))
                || (ruta.equals("/api/soap/cedula") && req.getMethod().equals("POST"))
                || (Set.of("/api/auth/login","/api/auth/registro").contains(ruta) && req.getMethod().equals("POST"))
                || (ruta.equals("/api/estado") && req.getMethod().equals("GET"));
        HttpSession sesion=req.getSession(false);
        if (ruta.startsWith("/api/soap/") && !publica) { json.error(res,404,"Ruta SOAP no encontrada"); return; }
        if (ruta.equals("/api/soap/cedula") && (req.getContentLengthLong() < 0 || req.getContentLengthLong() > 16384)) {
            json.error(res,413,"Envíe un mensaje SOAP de hasta 16 KiB con longitud conocida"); return;
        }
        if(!publica && (sesion==null || sesion.getAttribute("usuarioId")==null)) { json.error(res,401,"Inicie sesión para continuar"); return; }
        if(!lectura) {
            String esperado=sesion==null?null:(String)sesion.getAttribute("csrf");
            String recibido=req.getHeader("X-CSRF-Token");
            if(esperado==null || recibido==null || !MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8),recibido.getBytes(StandardCharsets.UTF_8)) || !mismoOrigen(req)) {
                json.error(res,403,"La sesión de seguridad cambió. Recargue la página e inténtelo de nuevo"); return;
            }
        }
        chain.doFilter(req,res);
    }
    private boolean mismoOrigen(HttpServletRequest req) {
        String origin=req.getHeader("Origin");
        if(origin==null) return true;
        try {
            URI uri=URI.create(origin);
            int port=uri.getPort()==-1?("https".equals(uri.getScheme())?443:80):uri.getPort();
            return req.getScheme().equals(uri.getScheme()) && req.getServerName().equalsIgnoreCase(uri.getHost()) && req.getServerPort()==port;
        } catch (IllegalArgumentException e) { return false; }
    }
}
