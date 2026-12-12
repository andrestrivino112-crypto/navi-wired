package ec.edu.naviwired.cliente.service;

import ec.edu.naviwired.cliente.model.Cliente;
import java.util.List;

/** Total de clientes del origen consultado y, si se pidió un código o un correo, hasta 20 coincidencias. */
public record ConsultaExterna(long total, List<Cliente> clientes) {}
