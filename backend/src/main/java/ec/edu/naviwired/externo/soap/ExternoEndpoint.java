package ec.edu.naviwired.externo.soap;

import ec.edu.naviwired.cliente.service.ClienteService;
import ec.edu.naviwired.shared.exception.ConflictoException;
import ec.edu.naviwired.shared.exception.NoEncontradoException;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;
import org.w3c.dom.Element;

/**
 * Capa de presentación SOAP: enruta Consultar y Registrar, delega en el MISMO ClienteService que usa el Servlet
 * (así las reglas no se duplican) y traduce los errores de negocio a un Fault «Client».
 */
@Endpoint
public class ExternoEndpoint {
    private static final String NS = "urn:naviwired:externo";
    private final ClienteService servicio;
    private final ExternoXml xml;

    public ExternoEndpoint(ClienteService servicio, ExternoXml xml) { this.servicio = servicio; this.xml = xml; }

    @PayloadRoot(namespace = NS, localPart = "Registrar")
    @ResponsePayload
    public Element registrar(@RequestPayload Element solicitud) {
        try { return xml.respuestaRegistrar(solicitud, servicio.registrarLote(xml.leerRegistrar(solicitud))); }
        catch (IllegalArgumentException | NoEncontradoException | ConflictoException e) { throw new FalloDelCliente(e.getMessage(), e); }
    }

    @PayloadRoot(namespace = NS, localPart = "Consultar")
    @ResponsePayload
    public Element consultar(@RequestPayload Element solicitud) {
        try { return xml.respuestaConsultar(solicitud, servicio.consultarExterno(xml.leerConsultar(solicitud))); }
        catch (IllegalArgumentException | NoEncontradoException | ConflictoException e) { throw new FalloDelCliente(e.getMessage(), e); }
    }
}
