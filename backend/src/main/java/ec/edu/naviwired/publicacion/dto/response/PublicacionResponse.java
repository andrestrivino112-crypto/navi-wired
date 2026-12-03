package ec.edu.naviwired.publicacion.dto.response;
public record PublicacionResponse(Long id, Long usuarioId, String alias, String contenido, String creadoEn, String editadoEn, String avatarUrl, long likes, long dislikes, String miReaccion) {}
