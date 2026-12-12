package ec.edu.naviwired.cliente.dto.request;

import java.util.List;

/** Lo que registra un sistema externo en una sola petición: su código de origen y de 1 a 2000 clientes. */
public record LoteExternoRequest(String origen, List<ClienteExternoRequest> registros) {}
