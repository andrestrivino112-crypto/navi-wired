package ec.edu.naviwired.shared.http;

import ec.edu.naviwired.shared.exception.*;
import ec.edu.naviwired.shared.dto.response.ApiError;
import jakarta.servlet.http.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.util.Map;

/** Se usa dentro de los servlets reales; no depende de ControllerAdvice. */
@Component
public class JsonHttp {
    private static final Logger LOG = LoggerFactory.getLogger(JsonHttp.class);
    private final JsonMapper mapper;
    public JsonHttp(JsonMapper mapper) { this.mapper = mapper; }
    @FunctionalInterface public interface Accion { void ejecutar() throws IOException; }
    public void atender(HttpServletResponse res, Accion accion) throws IOException {
        try { accion.ejecutar(); }
        catch (ServicioNoDisponibleException e) { error(res, 503, e.getMessage()); }
        catch (NoEncontradoException e) { error(res, 404, e.getMessage()); }
        catch (ConflictoException e) { error(res, 409, e.getMessage()); }
        catch (PermisoException e) { error(res, 403, e.getMessage()); }
        catch (JacksonException e) { error(res, 400, "El JSON enviado no es válido"); }
        catch (ValidacionException e) { escribir(res, 400, new ApiError(e.getMessage(), e.errores())); }
        catch (IllegalArgumentException e) { error(res, 400, e.getMessage()); }
        catch (RuntimeException e) {
            LOG.error("Error inesperado al procesar una petición", e);
            error(res, 500, "Error interno del servidor");
        }
    }
    public void escribir(HttpServletResponse res, int estado, Object contenido) throws IOException {
        res.setStatus(estado);
        res.setContentType("application/json");
        res.setCharacterEncoding("UTF-8");
        mapper.writeValue(res.getOutputStream(), contenido);
    }
    public void error(HttpServletResponse res, int estado, String mensaje) throws IOException {
        escribir(res, estado, new ApiError(mensaje));
    }
    public boolean exigirJson(HttpServletRequest req, HttpServletResponse res) throws IOException {
        String tipo = req.getContentType();
        if (tipo != null && tipo.split(";", 2)[0].strip().equalsIgnoreCase("application/json")) return true;
        error(res, 415, "Envíe el cuerpo en JSON (Content-Type: application/json)");
        return false;
    }
    public <T> T leer(HttpServletRequest req, Class<T> tipo) throws IOException {
        byte[] cuerpo = req.getInputStream().readNBytes(16385);
        if (cuerpo.length > 16384) throw new IllegalArgumentException("El cuerpo supera el límite de 16 KiB");
        T datos = mapper.readValue(cuerpo, tipo);
        if (datos == null) throw new IllegalArgumentException("Los datos son obligatorios");
        return datos;
    }
    public Long id(HttpServletRequest req, boolean obligatorio) {
        String ruta = req.getPathInfo();
        if (ruta == null || ruta.equals("/")) {
            if (obligatorio) throw new IllegalArgumentException("Indique el id en la URL: " + req.getMethod() + " " + req.getServletPath() + "/{id}");
            return null;
        }
        try {
            if (!ruta.matches("/[0-9]+")) throw new NumberFormatException();
            long id = Long.parseLong(ruta.substring(1));
            if (id < 1) throw new NumberFormatException();
            return id;
        } catch (NumberFormatException e) { throw new IllegalArgumentException("El id debe ser un número entero positivo"); }
    }
}
