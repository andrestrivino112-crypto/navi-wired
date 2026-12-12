package ec.edu.naviwired.cliente.dto.response;

import java.util.List;

/**
 * Resultado de registrar un lote ya validado. Siempre cumple recibidos = insertados + duplicados + rechazados.
 * duplicados: ese (origen, código) ya estaba. rechazados: el correo ya es de otro cliente (UNIQUE). rechazos trae como máximo 20.
 */
public record LoteResponse(int recibidos, int insertados, int duplicados, int rechazados, List<Rechazo> rechazos) {}
