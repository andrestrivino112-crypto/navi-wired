package ec.edu.naviwired.cliente.exception;

/** El lote completo no se puede procesar: está vacío, es demasiado grande, no dice su origen o trae registros inválidos. */
public class LoteInvalidoException extends IllegalArgumentException {
    public LoteInvalidoException(String mensaje) { super(mensaje); }
}
