package ec.edu.naviwired.cliente.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Datos de un cliente tal como llegan (REST/Servlet o SOAP). Estas anotaciones son las reglas del back: las ejecuta
 * ValidadorCliente para los dos caminos y los CHECK de PostgreSQL de schema.sql dicen lo mismo.
 */
public record ClienteRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 80, message = "El nombre admite hasta 80 caracteres") String nombre,
        @NotBlank(message = "El apellido es obligatorio")
        @Size(max = 80, message = "El apellido admite hasta 80 caracteres") String apellido,
        @NotBlank(message = "El correo es obligatorio")
        @Size(max = 120, message = "El correo admite hasta 120 caracteres")
        @Pattern(regexp = CORREO, message = "El formato del correo no es válido") String correo,
        @Size(max = 20, message = "El teléfono admite hasta 20 caracteres")
        @Pattern(regexp = TELEFONO, flags = Pattern.Flag.CASE_INSENSITIVE,
                message = "Revisa el teléfono. Usa números y, si corresponde, una extensión con ext.") String telefono) {
    public static final String CORREO = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";
    /** Vacío, o números con una extensión opcional («ext» o «x»). */
    public static final String TELEFONO = "^$|^\\+?[ ().-]*[0-9][0-9 ().-]*(?:(?:ext\\.?|x) *[0-9]+)?$";
}
