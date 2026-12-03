package ec.edu.naviwired.seguridad.controller;

import ec.edu.naviwired.seguridad.dto.request.*;
import ec.edu.naviwired.seguridad.dto.response.*;
import ec.edu.naviwired.seguridad.model.Preferencias;
import ec.edu.naviwired.seguridad.service.UsuarioService;
import ec.edu.naviwired.shared.http.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Map;

public class AuthServlet extends JsonServlet {
    private final UsuarioService service;
    public AuthServlet(UsuarioService service, JsonHttp json) { super(json); this.service=service; }
    @Override protected void doGet(HttpServletRequest req,HttpServletResponse res) throws IOException {
        if(!"/sesion".equals(req.getPathInfo())) { json.error(res,404,"Ruta no encontrada"); return; }
        HttpSession sesion=req.getSession();
        Long id=(Long)sesion.getAttribute("usuarioId");
        json.escribir(res,200,new SesionResponse(id==null?null:service.obtener(id),Sesiones.csrf(sesion)));
    }
    @Override protected void doPost(HttpServletRequest req,HttpServletResponse res) throws IOException {
        String ruta=req.getPathInfo();
        if("/logout".equals(ruta)) { req.getSession(false).invalidate(); res.setStatus(204); return; }
        if(!"/registro".equals(ruta) && !"/login".equals(ruta)) { json.error(res,404,"Ruta no encontrada"); return; }
        if(!json.exigirJson(req,res)) return;
        CredencialesRequest datos=json.leer(req,CredencialesRequest.class);
        UsuarioResponse usuario="/registro".equals(ruta)?service.registrar(datos):service.login(datos);
        if(usuario==null) { json.error(res,401,"Correo o contraseña incorrectos"); return; }
        json.escribir(res,"/registro".equals(ruta)?201:200,new SesionResponse(usuario,Sesiones.entrar(req,usuario.id())));
    }
    @Override protected void doPut(HttpServletRequest req,HttpServletResponse res) throws IOException {
        if(!json.exigirJson(req,res)) return;
        Long id=Sesiones.usuario(req);
        switch(req.getPathInfo()==null?"":req.getPathInfo()) {
            case "/perfil" -> json.escribir(res,200,service.perfil(id,json.leer(req,PerfilRequest.class)));
            case "/preferencias" -> json.escribir(res,200,service.preferencias(id,json.leer(req,PreferenciasRequest.class)));
            default -> json.error(res,404,"Ruta no encontrada");
        }
    }
}
