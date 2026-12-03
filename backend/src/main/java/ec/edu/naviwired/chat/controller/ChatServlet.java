package ec.edu.naviwired.chat.controller;
import ec.edu.naviwired.chat.dto.request.MensajeRequest;
import ec.edu.naviwired.chat.service.ChatService;
import ec.edu.naviwired.chat.mapper.MensajeDtoMapper;
import ec.edu.naviwired.chat.dto.response.ChatResponse;
import ec.edu.naviwired.seguridad.controller.Sesiones;
import ec.edu.naviwired.shared.http.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Map;

public class ChatServlet extends JsonServlet {
    private final ChatService service;
    public ChatServlet(ChatService service,JsonHttp json) { super(json);this.service=service; }
    @Override protected void doGet(HttpServletRequest q,HttpServletResponse r) throws IOException {
        if(!coleccion(q,r)) return;
        json.escribir(r,200,new ChatResponse(service.modo(),service.modelo(),service.memoria(Sesiones.usuario(q)),service.historial(Sesiones.usuario(q)).stream().map(MensajeDtoMapper::toResponse).toList()));
    }
    @Override protected void doPost(HttpServletRequest q,HttpServletResponse r) throws IOException {
        if(coleccion(q,r) && json.exigirJson(q,r)) json.escribir(r,201,service.enviar(Sesiones.usuario(q),json.leer(q,MensajeRequest.class).contenido()).stream().map(MensajeDtoMapper::toResponse).toList());
    }
    @Override protected void doDelete(HttpServletRequest q,HttpServletResponse r) throws IOException {
        if(coleccion(q,r)) { service.borrar(Sesiones.usuario(q));r.setStatus(204); }
    }
    private boolean coleccion(HttpServletRequest q,HttpServletResponse r) throws IOException {
        if(q.getPathInfo()==null || q.getPathInfo().equals("/")) return true;
        json.error(r,404,"El historial solo se consulta desde su propia sesión");return false;
    }
}
