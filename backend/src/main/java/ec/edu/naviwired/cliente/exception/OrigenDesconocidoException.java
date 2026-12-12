package ec.edu.naviwired.cliente.exception;

import ec.edu.naviwired.shared.exception.NoEncontradoException;

/** El origen no existe en el catálogo, está inactivo o no es un sistema externo. */
public class OrigenDesconocidoException extends NoEncontradoException {
    public OrigenDesconocidoException(String mensaje) { super(mensaje); }
}
