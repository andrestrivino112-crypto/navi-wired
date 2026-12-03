package ec.edu.naviwired.publicacion.controller;
import ec.edu.naviwired.publicacion.dto.request.PublicacionRequest;
import ec.edu.naviwired.publicacion.dto.request.ReaccionRequest;
import ec.edu.naviwired.publicacion.service.PublicacionService;
import ec.edu.naviwired.publicacion.service.ConsultaPublicacionesService;
import ec.edu.naviwired.publicacion.dto.request.PublicacionConsultaRequest;
import ec.edu.naviwired.publicacion.mapper.PublicacionDtoMapper;
import ec.edu.naviwired.seguridad.controller.Sesiones;
import ec.edu.naviwired.shared.http.*;
import jakarta.servlet.http.*;
import java.io.IOException;

public class PublicacionServlet extends JsonServlet {
    private final PublicacionService service;
    private final ConsultaPublicacionesService consultas;
    public PublicacionServlet(PublicacionService service,ConsultaPublicacionesService consultas,JsonHttp json) { super(json);this.service=service;this.consultas=consultas; }
    @Override protected void doGet(HttpServletRequest q,HttpServletResponse r) throws IOException {
        if(json.id(q,false)!=null) { json.error(r,404,"Use la lista de publicaciones");return; }
        var parametros=new ParametrosConsulta(q);
        if(parametros.tiene("buscar","autorId","reaccion","orden","direccion","pagina","tamano")) {
            var pagina=consultas.consultar(Sesiones.usuario(q),PublicacionConsultaRequest.desde(parametros));
            PaginacionHttp.aplicar(r,pagina);
            json.escribir(r,200,pagina.elementos().stream().map(PublicacionDtoMapper::toResponse).toList());
        } else json.escribir(r,200,service.recientes(Sesiones.usuario(q)).stream().map(PublicacionDtoMapper::toResponse).toList());
    }
    @Override protected void doPost(HttpServletRequest q,HttpServletResponse r) throws IOException {
        if(json.id(q,false)!=null) { json.error(r,405,"Para publicar use la colección sin id");return; }
        if(json.exigirJson(q,r)) json.escribir(r,201,PublicacionDtoMapper.toResponse(service.crear(Sesiones.usuario(q),json.leer(q,PublicacionRequest.class).contenido())));
    }
    @Override protected void doPut(HttpServletRequest q,HttpServletResponse r) throws IOException {
        Long reaccion=idReaccion(q);
        if(reaccion!=null) {
            if(json.exigirJson(q,r)) json.escribir(r,200,PublicacionDtoMapper.toResponse(service.reaccionar(Sesiones.usuario(q),reaccion,json.leer(q,ReaccionRequest.class).tipo())));
            return;
        }
        Long id=json.id(q,true);
        if(json.exigirJson(q,r)) json.escribir(r,200,PublicacionDtoMapper.toResponse(service.actualizar(Sesiones.usuario(q),id,json.leer(q,PublicacionRequest.class).contenido())));
    }
    @Override protected void doDelete(HttpServletRequest q,HttpServletResponse r) throws IOException {
        Long reaccion=idReaccion(q);
        if(reaccion!=null) {
            json.escribir(r,200,PublicacionDtoMapper.toResponse(service.reaccionar(Sesiones.usuario(q),reaccion,null)));return;
        }
        service.eliminar(Sesiones.usuario(q),json.id(q,true));r.setStatus(204);
    }
    private Long idReaccion(HttpServletRequest q) {
        String path=q.getPathInfo();
        if(path==null || !path.endsWith("/reaccion")) return null;
        try {
            if(!path.matches("/[0-9]+/reaccion")) throw new NumberFormatException();
            long id=Long.parseLong(path.substring(1,path.length()-9));
            if(id<1) throw new NumberFormatException();
            return id;
        } catch(NumberFormatException e) { throw new IllegalArgumentException("El id debe ser un número entero positivo"); }
    }
}
