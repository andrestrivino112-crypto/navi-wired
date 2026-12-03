package ec.edu.naviwired.perfil.controller;

import ec.edu.naviwired.perfil.service.PerfilImagenService;
import ec.edu.naviwired.seguridad.controller.Sesiones;
import ec.edu.naviwired.seguridad.service.UsuarioService;
import ec.edu.naviwired.shared.http.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;

public class PerfilImagenServlet extends JsonServlet {
    private final PerfilImagenService service;
    private final UsuarioService usuarios;
    public PerfilImagenServlet(PerfilImagenService service,UsuarioService usuarios,JsonHttp json) { super(json);this.service=service;this.usuarios=usuarios; }
    @Override protected void doGet(HttpServletRequest q,HttpServletResponse r) throws IOException {
        String ruta=q.getPathInfo();
        if(!q.getServletPath().equals("/api/perfiles") || ruta==null || !ruta.matches("/[1-9][0-9]*/(avatar|banner)")) { json.error(r,404,"Imagen no encontrada");return; }
        String[] partes=ruta.split("/");
        long id;
        try { id=Long.parseLong(partes[1]); } catch(NumberFormatException e) { json.error(r,400,"Id inválido");return; }
        byte[] bytes=service.obtener(id,partes[2]);
        r.setContentType("image/jpeg");r.setContentLength(bytes.length);r.getOutputStream().write(bytes);
    }
    private String tipoPropio(HttpServletRequest q,HttpServletResponse r) throws IOException {
        if(!q.getServletPath().equals("/api/perfil/imagenes") || q.getPathInfo()==null || !q.getPathInfo().matches("/(avatar|banner)")) { json.error(r,404,"Solo puede modificar las imágenes de su sesión");return null; }
        return q.getPathInfo().substring(1);
    }
    @Override protected void doPut(HttpServletRequest q,HttpServletResponse r) throws IOException {
        String tipo=tipoPropio(q,r);if(tipo==null) return;
        String mime=q.getContentType();
        if(mime==null || !Set.of("image/jpeg","image/png").contains(mime.split(";",2)[0].strip().toLowerCase(java.util.Locale.ROOT))) { json.error(r,415,"Envíe una imagen PNG o JPEG");return; }
        int limite=PerfilImagenService.limite(tipo);
        if(q.getContentLengthLong()>limite) { json.error(r,413,"El avatar admite 2 MiB; el banner, 5 MiB");return; }
        byte[] bytes=q.getInputStream().readNBytes(limite+1);
        if(bytes.length>limite) { json.error(r,413,"La imagen supera el límite permitido");return; }
        Long usuario=Sesiones.usuario(q);service.guardar(usuario,tipo,bytes);json.escribir(r,200,usuarios.obtener(usuario));
    }
    @Override protected void doDelete(HttpServletRequest q,HttpServletResponse r) throws IOException {
        String tipo=tipoPropio(q,r);if(tipo==null) return;
        Long usuario=Sesiones.usuario(q);service.eliminar(usuario,tipo);json.escribir(r,200,usuarios.obtener(usuario));
    }
}
