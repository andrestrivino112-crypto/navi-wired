package ec.edu.naviwired.externo.soap;

import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

/** Cómo se muestra un error de negocio en SOAP: un Fault «Client» con el motivo como texto. La anotación vive aquí, no en el negocio. */
@SoapFault(faultCode = FaultCode.CLIENT)
public class FalloDelCliente extends RuntimeException {
    public FalloDelCliente(String mensaje, Throwable causa) { super(mensaje, causa); }
}
