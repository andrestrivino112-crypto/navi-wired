package ec.edu.naviwired.cliente.model;

/** Fila del catálogo «origen»: tipo es «interno» (NAVI) o «externo» (un sistema que escribe por SOAP). */
public record Origen(Long id, String codigo, String nombre, String tipo, boolean activo) {}
