package ec.edu.naviwired.publicacion.model;
public record Publicacion(Long id, Long usuarioId, String alias, String contenido, String creadoEn,
                          String editadoEn, String avatarUrl, long likes, long dislikes, String miReaccion) {}
