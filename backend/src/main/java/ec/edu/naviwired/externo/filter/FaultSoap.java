package ec.edu.naviwired.externo.filter;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/** Escribe un SOAP Fault a mano, porque estos filtros responden antes de que Spring WS lea el mensaje. */
final class FaultSoap {
    private FaultSoap() {}

    /** @param codigo Client o Server; @param detalle XML interno de &lt;detail&gt; o cadena vacía */
    static void responder(HttpServletResponse res, int estado, String codigo, String texto, String detalle) throws IOException {
        res.setStatus(estado);
        res.setContentType("text/xml");
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write("<?xml version=\"1.0\" encoding=\"UTF-8\"?><soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"><soapenv:Body><soapenv:Fault>"
                + "<faultcode>soapenv:" + codigo + "</faultcode><faultstring>" + texto + "</faultstring>"
                + (detalle.isEmpty() ? "" : "<detail>" + detalle + "</detail>") + "</soapenv:Fault></soapenv:Body></soapenv:Envelope>");
    }
}
