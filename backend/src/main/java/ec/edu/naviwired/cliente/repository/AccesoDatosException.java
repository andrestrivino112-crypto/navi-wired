package ec.edu.naviwired.cliente.repository;
public class AccesoDatosException extends RuntimeException {
    public AccesoDatosException(String mensaje, Throwable causa) { super(mensaje, causa); }
}
