package ec.edu.naviwired.seguridad.controller;

import jakarta.servlet.http.*;
import java.security.SecureRandom;
import java.util.Base64;

/** Operaciones HTTP de sesión, separadas del servicio de negocio. */
public final class Sesiones {
    private static final SecureRandom RANDOM=new SecureRandom();
    private Sesiones() {}
    public static Long usuario(HttpServletRequest req) { return (Long)req.getSession(false).getAttribute("usuarioId"); }
    public static String csrf(HttpSession sesion) {
        synchronized(sesion) {
            String token=(String)sesion.getAttribute("csrf");
            if(token==null) { byte[] bytes=new byte[32]; RANDOM.nextBytes(bytes); token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); sesion.setAttribute("csrf",token); }
            return token;
        }
    }
    public static String entrar(HttpServletRequest req, Long id) {
        HttpSession sesion=req.getSession();
        req.changeSessionId();
        sesion.setAttribute("usuarioId",id);
        sesion.removeAttribute("csrf");
        return csrf(sesion);
    }
}
