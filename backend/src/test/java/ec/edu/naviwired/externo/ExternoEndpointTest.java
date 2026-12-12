package ec.edu.naviwired.externo;

import ec.edu.naviwired.cliente.FakesCliente;
import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.service.ClienteService;
import ec.edu.naviwired.cliente.exception.LoteInvalidoException;
import ec.edu.naviwired.cliente.exception.OrigenDesconocidoException;
import ec.edu.naviwired.externo.soap.ExternoEndpoint;
import ec.edu.naviwired.externo.soap.ExternoXml;
import ec.edu.naviwired.externo.soap.FalloDelCliente;
import ec.edu.naviwired.shared.exception.ValidacionException;
import org.junit.jupiter.api.Test;
import org.w3c.dom.*;
import org.xml.sax.InputSource;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** El endpoint SOAP y el Servlet usan el MISMO ClienteService: aquí se prueba que lo registrado por SOAP es lo que ve el CRUD. */
class ExternoEndpointTest {
    static final String NS = "urn:naviwired:externo";
    final FakesCliente.RepoFalso repo = new FakesCliente.RepoFalso();
    final ClienteService servicio = FakesCliente.servicioSobre(repo);
    final ExternoEndpoint endpoint = new ExternoEndpoint(servicio, new ExternoXml());

    static Element xml(String texto) throws Exception {
        var f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        return f.newDocumentBuilder().parse(new InputSource(new StringReader(texto))).getDocumentElement();
    }
    static List<Element> hijos(Element padre, String nombre) {
        List<Element> lista = new ArrayList<>();
        for (Node n = padre.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element e && NS.equals(e.getNamespaceURI()) && nombre.equals(e.getLocalName())) lista.add(e);
        return lista;
    }
    static String texto(Element padre, String nombre) { var l = hijos(padre, nombre); return l.isEmpty() ? null : l.get(0).getTextContent(); }
    static String registro(String codigo, String nombre, String correo) {
        return "<registro><codigoExterno>" + codigo + "</codigoExterno><nombre>" + nombre + "</nombre><apellido>Paz</apellido><correo>" + correo + "</correo></registro>";
    }
    static String registrar(String sistema, String... registros) {
        return "<Registrar xmlns=\"" + NS + "\">" + (sistema == null ? "" : "<sistema>" + sistema + "</sistema>") + String.join("", registros) + "</Registrar>";
    }

    @Test void registrarDevuelveLosConteos() throws Exception {
        servicio.registrarCliente(new ClienteRequest("Otra", "Persona", "e@x.co", ""));    // ya usa el correo del segundo registro
        var r = endpoint.registrar(xml(registrar("SIM-FACT", registro("EXT-1", "Ana", "a@x.co"), registro("EXT-2", "Eva", "e@x.co"), registro("EXT-3", "Ivo", "i@x.co"), registro("EXT-3", "Ivo", "i@x.co"))));
        assertEquals(NS, r.getNamespaceURI()); assertEquals("RegistrarResponse", r.getLocalName());
        assertEquals("4", texto(r, "recibidos")); assertEquals("2", texto(r, "insertados"));
        assertEquals("1", texto(r, "duplicados")); assertEquals("1", texto(r, "rechazados"));
        var rechazo = hijos(r, "rechazo");
        assertEquals(1, rechazo.size());
        assertEquals("2", texto(rechazo.get(0), "posicion")); assertEquals("EXT-2", texto(rechazo.get(0), "codigoExterno"));
        assertTrue(texto(rechazo.get(0), "motivo").contains("correo"));
    }

    @Test void unRegistroInvalidoEsUnFaultQueDiceCualYNoGuardaNada() {
        var fault = assertThrows(FalloDelCliente.class, () -> endpoint.registrar(xml(registrar("SIM-FACT",
                registro("EXT-1", "Ana", "a@x.co"), registro("EXT-2", "Eva", "sin-arroba")))));
        assertTrue(fault.getMessage().contains("#2") && fault.getMessage().contains("EXT-2") && fault.getMessage().contains("correo"), fault.getMessage());
        assertInstanceOf(LoteInvalidoException.class, fault.getCause());
        assertEquals(0, repo.count(), "ni siquiera el registro válido del mismo mensaje");
    }

    @Test void loRegistradoPorSoapEsUnClienteDelCrudConSuOrigen() throws Exception {
        endpoint.registrar(xml(registrar("SIM-FACT", registro("EXT-1", "Ana", "a@x.co"))));
        var visto = servicio.listarClientes().get(0);        // lo que lista el Servlet
        assertEquals("a@x.co", visto.correo()); assertEquals("SIM-FACT", visto.origen()); assertEquals("EXT-1", visto.codigoExterno());
        servicio.registrarCliente(new ClienteRequest("María", "Pérez", "maria@x.co", "0991112233"));   // lo que crea el Servlet
        var r = endpoint.consultar(xml("<Consultar xmlns=\"" + NS + "\"><sistema>SIM-FACT</sistema><correo>MARIA@x.co</correo></Consultar>"));
        var encontrado = hijos(r, "registro").get(0);
        assertEquals("María", texto(encontrado, "nombre")); assertEquals("NAVI", texto(encontrado, "origen"));
        assertEquals("0991112233", texto(encontrado, "telefono"));
    }

    @Test void caracteresEspecialesHacenElViajeCompleto() throws Exception {
        String esperado = "Zoë & <Co> \"x\" 😀";
        endpoint.registrar(xml(registrar("SIM-FACT", registro("EXT-9", "Zoë &amp; &lt;Co&gt; \"x\" 😀", "z@x.co"))));
        assertEquals(esperado, repo.filas.values().iterator().next().nombre());
        var r = endpoint.consultar(xml("<Consultar xmlns=\"" + NS + "\"><sistema>SIM-FACT</sistema><codigoExterno>EXT-9</codigoExterno></Consultar>"));
        assertEquals("ConsultarResponse", r.getLocalName());
        assertEquals(esperado, texto(hijos(r, "registro").get(0), "nombre"));
        assertEquals("SIM-FACT", texto(hijos(r, "registro").get(0), "origen"));
    }

    @Test void unRegistroSinTelefonoSeAcepta() throws Exception {
        var r = endpoint.registrar(xml(registrar("SIM-FACT", registro("EXT-1", "Ana", "a@x.co"))));
        assertEquals("1", texto(r, "insertados"));
        assertEquals("", repo.filas.values().iterator().next().telefono());
    }

    @Test void faltaElSistemaOLosRegistrosEsUnFaultDelCliente() {
        assertThrows(FalloDelCliente.class, () -> endpoint.registrar(xml(registrar(null, registro("EXT-1", "Ana", "a@x.co")))));
        assertThrows(FalloDelCliente.class, () -> endpoint.registrar(xml(registrar("SIM-FACT"))));
        var desconocido = assertThrows(FalloDelCliente.class, () -> endpoint.registrar(xml(registrar("NO-EXISTE", registro("EXT-1", "Ana", "a@x.co")))));
        assertTrue(desconocido.getMessage().contains("NO-EXISTE"), "el Fault conserva el motivo del negocio");
        assertInstanceOf(OrigenDesconocidoException.class, desconocido.getCause());
    }

    @Test void elFaultDelClienteLlevaLaAnotacionSoapYElNegocioNo() {
        var anotacion = FalloDelCliente.class.getAnnotation(org.springframework.ws.soap.server.endpoint.annotation.SoapFault.class);
        assertNotNull(anotacion, "la traducción a SOAP vive en la capa de presentación");
        assertEquals(org.springframework.ws.soap.server.endpoint.annotation.FaultCode.CLIENT, anotacion.faultCode());
        for (Class<?> negocio : new Class<?>[]{LoteInvalidoException.class, OrigenDesconocidoException.class, ValidacionException.class})
            assertNull(negocio.getAnnotation(org.springframework.ws.soap.server.endpoint.annotation.SoapFault.class), negocio.getSimpleName());
    }

    @Test void unSistemaAnidadoNoSeTomaComoSistemaDelMensaje() {
        // «sistema» dentro de un registro no es el hijo directo del payload.
        String raro = "<Registrar xmlns=\"" + NS + "\"><registro><sistema>SIM-FACT</sistema><codigoExterno>EXT-1</codigoExterno><nombre>Ana</nombre><apellido>Paz</apellido><correo>a@x.co</correo></registro></Registrar>";
        assertThrows(FalloDelCliente.class, () -> endpoint.registrar(xml(raro)));
    }

    @Test void consultarSinCriterioDevuelveSoloElTotal() throws Exception {
        endpoint.registrar(xml(registrar("SIM-FACT", registro("EXT-1", "Ana", "a@x.co"), registro("EXT-2", "Eva", "e@x.co"))));
        var r = endpoint.consultar(xml("<Consultar xmlns=\"" + NS + "\"><sistema>SIM-FACT</sistema></Consultar>"));
        assertEquals("2", texto(r, "total")); assertTrue(hijos(r, "registro").isEmpty());
    }

    @Test void elWsdlEsXmlBienFormadoConAmbasOperaciones() throws Exception {
        Element wsdl;
        try (InputStream in = getClass().getResourceAsStream("/wsdl/externo.wsdl")) {
            var f = DocumentBuilderFactory.newInstance(); f.setNamespaceAware(true);
            wsdl = f.newDocumentBuilder().parse(in).getDocumentElement();
        }
        String w = "http://schemas.xmlsoap.org/wsdl/", s = "http://schemas.xmlsoap.org/wsdl/soap/", xs = "http://www.w3.org/2001/XMLSchema";
        assertEquals(NS, wsdl.getAttribute("targetNamespace"));
        Set<String> operaciones = new TreeSet<>();
        var ops = ((Element) wsdl.getElementsByTagNameNS(w, "portType").item(0)).getElementsByTagNameNS(w, "operation");
        for (int i = 0; i < ops.getLength(); i++) operaciones.add(((Element) ops.item(i)).getAttribute("name"));
        assertEquals(Set.of("Consultar", "Registrar"), operaciones);
        assertEquals("/api/soap/externo", ((Element) wsdl.getElementsByTagNameNS(s, "address").item(0)).getAttribute("location"));
        Set<String> elementos = new TreeSet<>();
        var els = wsdl.getElementsByTagNameNS(xs, "element");
        for (int i = 0; i < els.getLength(); i++) if (((Element) els.item(i)).getParentNode().getLocalName().equals("schema")) elementos.add(((Element) els.item(i)).getAttribute("name"));
        assertEquals(Set.of("Consultar", "ConsultarResponse", "Registrar", "RegistrarResponse"), elementos);
    }
}
