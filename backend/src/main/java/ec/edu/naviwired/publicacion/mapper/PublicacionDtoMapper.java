package ec.edu.naviwired.publicacion.mapper;
import ec.edu.naviwired.publicacion.model.Publicacion;
import ec.edu.naviwired.publicacion.dto.response.PublicacionResponse;
public final class PublicacionDtoMapper {
    private PublicacionDtoMapper() {}
    public static PublicacionResponse toResponse(Publicacion value) {
        return new PublicacionResponse(value.id(), value.usuarioId(), value.alias(), value.contenido(), value.creadoEn(), value.editadoEn(), value.avatarUrl(), value.likes(), value.dislikes(), value.miReaccion());
    }
}
