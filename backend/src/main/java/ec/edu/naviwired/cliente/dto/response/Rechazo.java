package ec.edu.naviwired.cliente.dto.response;

/** Un cliente del lote que no se guardó; posicion empieza en 1. */
public record Rechazo(int posicion, String codigoExterno, String motivo) {}
