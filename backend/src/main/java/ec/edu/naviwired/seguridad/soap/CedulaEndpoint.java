package ec.edu.naviwired.seguridad.soap;

import ec.edu.naviwired.seguridad.service.CedulaService;
import org.springframework.ws.server.endpoint.annotation.*;
import org.w3c.dom.Element;

@Endpoint
public class CedulaEndpoint {
    private static final String NS = "urn:naviwired:cedula";
    private final CedulaService cedulas;

    public CedulaEndpoint(CedulaService cedulas) {
        this.cedulas = cedulas;
    }

    private String numeroDe(Element solicitud) {
        var numeros = solicitud.getElementsByTagNameNS(NS, "numero");
        var numero = numeros.item(0);
        return numeros.getLength() == 1 && numero.getParentNode() == solicitud
                ? numero.getTextContent() : null;
    }

    @PayloadRoot(namespace = NS, localPart = "ComprobarFormato")
    @ResponsePayload
    public Element comprobarFormato(@RequestPayload Element solicitud) {
        Element respuesta = solicitud.getOwnerDocument().createElementNS(NS, "ComprobarFormatoResponse");
        agregar(respuesta, "valida", Boolean.toString(cedulas.esValida(numeroDe(solicitud))));
        return respuesta;
    }

    @PayloadRoot(namespace = NS, localPart = "ValidarCedula")
    @ResponsePayload
    public Element validar(@RequestPayload Element solicitud) {
        var reto = cedulas.verificar(numeroDe(solicitud));
        Element respuesta = solicitud.getOwnerDocument().createElementNS(NS, "ValidarCedulaResponse");
        agregar(respuesta, "valida", Boolean.toString(reto.isPresent()));
        reto.ifPresent(pregunta -> {
            agregar(respuesta, "retoId", pregunta.id());
            agregar(respuesta, "pregunta", pregunta.texto());
        });
        return respuesta;
    }

    private static void agregar(Element padre, String nombre, String valor) {
        Element campo = padre.getOwnerDocument().createElementNS(NS, nombre);
        campo.setTextContent(valor);
        padre.appendChild(campo);
    }
}
