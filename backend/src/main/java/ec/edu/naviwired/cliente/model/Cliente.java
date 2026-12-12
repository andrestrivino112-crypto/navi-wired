package ec.edu.naviwired.cliente.model;

/** Un cliente y de dónde llegó: origen es el código del catálogo (NAVI o un sistema externo) y codigoExterno solo existe si lo envió un sistema externo. */
public record Cliente(Long id, String nombre, String apellido, String correo, String telefono, String origen, String origenNombre, String codigoExterno) {
    /** Un cliente por guardar: todavía no tiene id ni nombre de origen. */
    public static Cliente nuevo(String nombre, String apellido, String correo, String telefono, String origen, String codigoExterno) {
        return new Cliente(null, nombre, apellido, correo, telefono, origen, null, codigoExterno);
    }
}
