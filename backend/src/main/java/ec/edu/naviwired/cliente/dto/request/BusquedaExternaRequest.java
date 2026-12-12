package ec.edu.naviwired.cliente.dto.request;

/** Consulta de un sistema externo: por código dentro de su origen y/o por correo (único en todo NAVI). Sin criterios devuelve solo el total. */
public record BusquedaExternaRequest(String origen, String codigoExterno, String correo) {}
