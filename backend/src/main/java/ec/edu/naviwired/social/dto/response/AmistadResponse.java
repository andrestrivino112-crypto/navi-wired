package ec.edu.naviwired.social.dto.response;
public record AmistadResponse(Long id, Long usuarioId, String alias, String avatarUrl, String estado, boolean enviada, long sinLeer, String ultimoMensaje, String actualizadoEn) {}
