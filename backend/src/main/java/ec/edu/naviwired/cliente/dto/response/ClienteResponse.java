package ec.edu.naviwired.cliente.dto.response;

public record ClienteResponse(Long id, String nombre, String apellido, String correo, String telefono, String origen, String origenNombre, String codigoExterno) {}
