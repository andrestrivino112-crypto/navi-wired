package ec.edu.naviwired.cliente.service;
import ec.edu.naviwired.shared.exception.NoEncontradoException;
public class ClienteNoEncontradoException extends NoEncontradoException {
    public ClienteNoEncontradoException(String mensaje) { super(mensaje); }
}
