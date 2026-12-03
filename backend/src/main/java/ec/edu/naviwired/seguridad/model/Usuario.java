package ec.edu.naviwired.seguridad.model;
/** Modelo interno: jamás se serializa a una respuesta. */
public record Usuario(Long id, String alias, String correo, String passwordHash, String descripcion, String preferencias) {}
