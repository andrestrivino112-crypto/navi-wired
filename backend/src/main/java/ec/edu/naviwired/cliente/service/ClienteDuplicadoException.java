package ec.edu.naviwired.cliente.service;
import ec.edu.naviwired.shared.exception.ConflictoException;
public class ClienteDuplicadoException extends ConflictoException {
    public ClienteDuplicadoException(String mensaje) { super(mensaje); }
}
