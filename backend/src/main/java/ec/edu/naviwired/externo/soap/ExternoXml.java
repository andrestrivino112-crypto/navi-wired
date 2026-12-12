package ec.edu.naviwired.externo.soap;

import ec.edu.naviwired.cliente.dto.request.BusquedaExternaRequest;
import ec.edu.naviwired.cliente.dto.request.ClienteExternoRequest;
import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.dto.request.LoteExternoRequest;
import ec.edu.naviwired.cliente.dto.response.LoteResponse;
import ec.edu.naviwired.cliente.dto.response.Rechazo;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.service.ConsultaExterna;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import java.util.ArrayList;
import java.util.List;

/** Traduce el XML del contrato externo.wsdl a los DTO del servicio de clientes y de vuelta. Es lo único del módulo que conoce la forma del mensaje. */
@Component
public class ExternoXml {
    private static final String NS = "urn:naviwired:externo";

    public LoteExternoRequest leerRegistrar(Element solicitud) {
        List<ClienteExternoRequest> registros = new ArrayList<>();
        for (Element e : hijos(solicitud, "registro"))
            registros.add(new ClienteExternoRequest(texto(e, "codigoExterno"),
                    new ClienteRequest(texto(e, "nombre"), texto(e, "apellido"), texto(e, "correo"), texto(e, "telefono"))));
        return new LoteExternoRequest(texto(solicitud, "sistema"), registros);
    }

    public BusquedaExternaRequest leerConsultar(Element solicitud) {
        return new BusquedaExternaRequest(texto(solicitud, "sistema"), texto(solicitud, "codigoExterno"), texto(solicitud, "correo"));
    }

    public Element respuestaRegistrar(Element solicitud, LoteResponse lote) {
        Element respuesta = crear(solicitud, "RegistrarResponse");
        agregar(respuesta, "recibidos", lote.recibidos());
        agregar(respuesta, "insertados", lote.insertados());
        agregar(respuesta, "duplicados", lote.duplicados());
        agregar(respuesta, "rechazados", lote.rechazados());
        for (Rechazo rechazo : lote.rechazos()) {
            Element e = crear(solicitud, "rechazo");
            agregar(e, "posicion", rechazo.posicion());
            if (rechazo.codigoExterno() != null) agregar(e, "codigoExterno", rechazo.codigoExterno());
            agregar(e, "motivo", rechazo.motivo());
            respuesta.appendChild(e);
        }
        return respuesta;
    }

    public Element respuestaConsultar(Element solicitud, ConsultaExterna consulta) {
        Element respuesta = crear(solicitud, "ConsultarResponse");
        agregar(respuesta, "total", consulta.total());
        for (Cliente c : consulta.clientes()) {
            Element e = crear(solicitud, "registro");
            if (c.codigoExterno() != null) agregar(e, "codigoExterno", c.codigoExterno());
            agregar(e, "nombre", c.nombre());
            agregar(e, "apellido", c.apellido());
            agregar(e, "correo", c.correo());
            agregar(e, "telefono", c.telefono());
            agregar(e, "origen", c.origen());
            respuesta.appendChild(e);
        }
        return respuesta;
    }

    /** Solo los hijos directos: un «sistema» dentro de un registro no es el sistema del mensaje. */
    private static List<Element> hijos(Element padre, String nombre) {
        List<Element> lista = new ArrayList<>();
        for (Node n = padre.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element e && NS.equals(e.getNamespaceURI()) && nombre.equals(e.getLocalName())) lista.add(e);
        return lista;
    }

    private static String texto(Element padre, String nombre) {
        List<Element> encontrados = hijos(padre, nombre);
        return encontrados.isEmpty() ? null : encontrados.get(0).getTextContent();
    }

    private static Element crear(Element origen, String nombre) { return origen.getOwnerDocument().createElementNS(NS, nombre); }

    private static void agregar(Element padre, String nombre, Object valor) {
        Element campo = crear(padre, nombre);
        campo.setTextContent(String.valueOf(valor));
        padre.appendChild(campo);
    }
}
