package ec.edu.naviwired.cliente.service;

import ec.edu.naviwired.cliente.dto.request.ClienteExternoRequest;
import ec.edu.naviwired.cliente.dto.request.ClienteRequest;

/** Una sola fuente de reglas para los clientes, venga el dato del front (REST/Servlet) o de un sistema externo (SOAP). */
public interface ValidadorCliente {
    /**
     * Normaliza (sin espacios sobrantes, correo en minúsculas, teléfono nulo = vacío) y valida.
     * @param telefonoAnterior teléfono guardado hoy, si se está editando: un teléfono antiguo sin cambios no se revalida
     * @throws ec.edu.naviwired.shared.exception.ValidacionException con un mensaje por campo
     */
    ClienteRequest validar(ClienteRequest datos, String telefonoAnterior);

    /** Lo mismo para un cliente de un sistema externo, incluido su código; los errores del cliente se informan con el nombre del campo, sin prefijo. */
    ClienteExternoRequest validarExterno(ClienteExternoRequest registro);
}
