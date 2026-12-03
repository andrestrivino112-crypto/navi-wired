package ec.edu.naviwired.seguridad.dto.response;
public record UsuarioResponse(Long id, String alias, String correo, String descripcion, PreferenciasResponse preferencias,String avatarUrl,String bannerUrl) {}
