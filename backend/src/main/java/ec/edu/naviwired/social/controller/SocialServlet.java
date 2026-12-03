package ec.edu.naviwired.social.controller;
import ec.edu.naviwired.social.service.SocialService;
import ec.edu.naviwired.social.service.ConsultaPersonasService;
import ec.edu.naviwired.social.dto.request.*;
import ec.edu.naviwired.social.dto.response.ConversacionResponse;
import ec.edu.naviwired.social.mapper.SocialDtoMapper;
import ec.edu.naviwired.seguridad.controller.Sesiones;
import ec.edu.naviwired.shared.http.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;

public class SocialServlet extends JsonServlet {
    private final SocialService service;
    private final ConsultaPersonasService consultas;
    public SocialServlet(SocialService service,ConsultaPersonasService consultas,JsonHttp json) { super(json);this.service=service;this.consultas=consultas; }
    private String ruta(HttpServletRequest q) { return q.getServletPath()+(q.getPathInfo()==null?"":q.getPathInfo()); }
    private Long numero(String n) { try { long id=Long.parseLong(n);if(id<1) throw new NumberFormatException();return id; } catch(NumberFormatException e) { throw new IllegalArgumentException("El id debe ser un entero positivo"); } }
    private Long id(String ruta) { return numero(ruta.split("/")[3]); }
    @Override protected void doGet(HttpServletRequest q,HttpServletResponse r) throws IOException {
        String ruta=ruta(q);Long yo=Sesiones.usuario(q);
        if(ruta.equals("/api/usuarios")) {
            var parametros=new ParametrosConsulta(q);
            if(parametros.tiene("pagina","tamano","orden","direccion")) {
                var pagina=consultas.consultar(yo,PersonaConsultaRequest.desde(parametros));
                PaginacionHttp.aplicar(r,pagina);
                json.escribir(r,200,pagina.elementos().stream().map(SocialDtoMapper::toResponse).toList());
            } else json.escribir(r,200,service.buscar(yo,q.getParameter("buscar")).stream().map(SocialDtoMapper::toResponse).toList());
        }
        else if(ruta.equals("/api/amigos") || ruta.equals("/api/amigos/")) json.escribir(r,200,service.amistades(yo).stream().map(SocialDtoMapper::toResponse).toList());
        else if(ruta.matches("/api/conversaciones/[0-9]+/mensajes")) {
            Long antes=q.getParameter("antes")==null?null:numero(q.getParameter("antes"));
            var mensajes=service.mensajes(yo,id(ruta),antes);json.escribir(r,200,new ConversacionResponse(mensajes.stream().map(SocialDtoMapper::toResponse).toList(),mensajes.size()==50));
        } else if(ruta.matches("/api/mensajes/[0-9]+/archivo")) archivo(q,r,yo,id(ruta));
        else json.error(r,404,"Ruta social no encontrada");
    }
    @Override protected void doPost(HttpServletRequest q,HttpServletResponse r) throws IOException {
        String ruta=ruta(q);Long yo=Sesiones.usuario(q);
        if(ruta.equals("/api/amigos") || ruta.equals("/api/amigos/")) { if(json.exigirJson(q,r)) json.escribir(r,201,SocialDtoMapper.toResponse(service.solicitar(yo,json.leer(q,SolicitudAmistadRequest.class).alias()))); }
        else if(ruta.matches("/api/conversaciones/[0-9]+/mensajes")) { if(json.exigirJson(q,r)) json.escribir(r,201,SocialDtoMapper.toResponse(service.texto(yo,id(ruta),json.leer(q,MensajeDirectoRequest.class).contenido()))); }
        else if(ruta.matches("/api/conversaciones/[0-9]+/(fotos|voz)")) {
            Long id=id(ruta);service.comprobarEnvio(yo,id);
            boolean foto=ruta.endsWith("/fotos");String mime=q.getContentType()==null?"":q.getContentType().split(";",2)[0].strip().toLowerCase(Locale.ROOT);
            Set<String> tipos=foto?Set.of("image/png","image/jpeg"):Set.of("audio/webm","audio/ogg","audio/mp4","audio/x-m4a","audio/wav","audio/x-wav");
            if(!tipos.contains(mime)) { json.error(r,415,foto?"Envía una foto PNG o JPEG":"Envía audio WebM, OGG, M4A o WAV");return; }
            int limite=(foto?5:8)*1024*1024;
            if(q.getContentLengthLong()>limite) { json.error(r,413,"El archivo supera el límite de "+(foto?5:8)+" MiB");return; }
            byte[] bytes=q.getInputStream().readNBytes(limite+1);
            if(bytes.length==0 || bytes.length>limite) { json.error(r,bytes.length==0?400:413,"El archivo está vacío o supera el límite permitido");return; }
            json.escribir(r,201,SocialDtoMapper.toResponse(foto?service.foto(yo,id,bytes):service.voz(yo,id,bytes)));
        } else json.error(r,404,"Ruta social no encontrada");
    }
    @Override protected void doPut(HttpServletRequest q,HttpServletResponse r) throws IOException {
        String ruta=ruta(q);Long yo=Sesiones.usuario(q);
        if(!json.exigirJson(q,r)) return;
        if(ruta.matches("/api/amigos/[0-9]+")) { service.responder(yo,id(ruta),json.leer(q,EstadoAmistadRequest.class).estado());json.escribir(r,200,service.amistades(yo).stream().map(SocialDtoMapper::toResponse).toList()); }
        else if(ruta.matches("/api/mensajes/[0-9]+")) json.escribir(r,200,SocialDtoMapper.toResponse(service.editar(yo,id(ruta),json.leer(q,MensajeDirectoRequest.class).contenido())));
        else if(ruta.matches("/api/conversaciones/[0-9]+/lectura")) { service.lectura(yo,id(ruta),json.leer(q,LecturaRequest.class).hastaId());r.setStatus(204); }
        else json.error(r,404,"Ruta social no encontrada");
    }
    @Override protected void doDelete(HttpServletRequest q,HttpServletResponse r) throws IOException {
        String ruta=ruta(q);
        if(ruta.matches("/api/amigos/[0-9]+")) { service.quitar(Sesiones.usuario(q),id(ruta));r.setStatus(204); }
        else json.error(r,404,"Ruta social no encontrada");
    }
    private void archivo(HttpServletRequest q,HttpServletResponse r,Long yo,Long id) throws IOException {
        var archivo=service.archivo(yo,id);byte[] bytes=archivo.datos();int inicio=0,fin=bytes.length-1;String range=q.getHeader("Range");
        if(range!=null) {
            try {
                if(!range.matches("bytes=[0-9]*-[0-9]*") || range.equals("bytes=-")) throw new IllegalArgumentException();
                String[] limites=range.substring(6).split("-",-1);
                if(limites[0].isEmpty()) { long n=Long.parseLong(limites[1]);if(n<1) throw new IllegalArgumentException();inicio=(int)Math.max(0,bytes.length-n); }
                else { inicio=Math.toIntExact(Long.parseLong(limites[0]));if(!limites[1].isEmpty()) fin=(int)Math.min(fin,Long.parseLong(limites[1])); }
                if(inicio<0 || inicio>=bytes.length || fin<inicio) throw new IllegalArgumentException();
            } catch(IllegalArgumentException | ArithmeticException e) { r.setHeader("Content-Range","bytes */"+bytes.length);json.error(r,416,"Rango de archivo inválido");return; }
            r.setStatus(206);r.setHeader("Content-Range","bytes "+inicio+"-"+fin+"/"+bytes.length);
        }
        r.setHeader("Accept-Ranges","bytes");r.setHeader("Content-Disposition","inline; filename=\""+(archivo.mime().equals("image/jpeg")?"foto.jpg":"nota.m4a")+"\"");
        r.setContentType(archivo.mime());r.setContentLength(fin-inicio+1);r.getOutputStream().write(bytes,inicio,fin-inicio+1);
    }
}
