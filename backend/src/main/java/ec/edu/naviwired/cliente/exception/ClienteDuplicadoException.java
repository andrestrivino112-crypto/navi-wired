package ec.edu.naviwired.cliente.exception;
import ec.edu.naviwired.shared.exception.ConflictoException;
public class ClienteDuplicadoException extends ConflictoException {
    public ClienteDuplicadoException(String mensaje) { super(mensaje); }
}
