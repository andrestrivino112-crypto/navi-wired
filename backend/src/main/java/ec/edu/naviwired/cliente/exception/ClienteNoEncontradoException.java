package ec.edu.naviwired.cliente.exception;
import ec.edu.naviwired.shared.exception.NoEncontradoException;
public class ClienteNoEncontradoException extends NoEncontradoException {
    public ClienteNoEncontradoException(String mensaje) { super(mensaje); }
}
